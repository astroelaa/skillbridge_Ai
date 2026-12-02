import asyncio
import os
import re
from dataclasses import dataclass
from typing import Awaitable, Callable, Protocol, cast
from urllib.parse import quote

import httpx
from pydantic import BaseModel, ConfigDict, Field, ValidationError, field_validator

from app.schemas import CatalogueMatch


class CatalogueToolError(Exception):
    def __init__(self, code: str):
        super().__init__(code)
        self.code = code


class ToolArguments(BaseModel):
    model_config = ConfigDict(extra="forbid")


class SearchCatalogueArgs(ToolArguments):
    query: str = Field(min_length=1, max_length=400)
    limit: int = Field(default=5, ge=1, le=5, strict=True)

    @field_validator("query", mode="before")
    @classmethod
    def trim_query(cls, value: str) -> str:
        return value.strip() if isinstance(value, str) else value


class GetCourseArgs(ToolArguments):
    id: str = Field(min_length=1, max_length=120)

    @field_validator("id", mode="before")
    @classmethod
    def trim_course_id(cls, value: str) -> str:
        return value.strip() if isinstance(value, str) else value


class CatalogueRetriever(Protocol):
    async def search(self, query: str, limit: int) -> list[CatalogueMatch]:
        ...

    async def get_course(self, course_id: str) -> CatalogueMatch | None:
        ...


class ContextCatalogueRetriever:
    def __init__(self, context: list[CatalogueMatch]):
        self.context = context

    async def search(self, query: str, limit: int) -> list[CatalogueMatch]:
        query_terms = _terms(query)
        if not query_terms:
            return []

        ranked = []
        for index, match in enumerate(self.context):
            match_terms = _terms(f"{match.name} {match.content}")
            score = len(query_terms.intersection(match_terms))
            if score:
                ranked.append((score, index, match))
        ranked.sort(key=lambda result: (-result[0], result[1]))
        return [match for _, _, match in ranked[:limit]]

    async def get_course(self, course_id: str) -> CatalogueMatch | None:
        return next((match for match in self.context if match.id == course_id), None)


class BackendCatalogueRetriever:
    def __init__(self, base_url: str, internal_key: str, timeout_seconds: float):
        self.base_url = base_url.rstrip("/")
        self.internal_key = internal_key
        self.timeout_seconds = timeout_seconds

    async def search(self, query: str, limit: int) -> list[CatalogueMatch]:
        data = await self._request_json(
            "POST",
            "/search",
            body={"query": query, "limit": limit},
        )
        matches = data.get("matches")
        if not isinstance(matches, list):
            raise CatalogueToolError("invalid_backend_response")
        return _parse_matches(matches[:limit])

    async def get_course(self, course_id: str) -> CatalogueMatch | None:
        data = await self._request_json(
            "GET",
            f"/courses/{quote(course_id, safe='')}",
            not_found_code="not_found",
        )
        course = data.get("course")
        if not isinstance(course, dict):
            raise CatalogueToolError("invalid_backend_response")
        matches = _parse_matches([course])
        if matches[0].id != course_id:
            raise CatalogueToolError("invalid_backend_response")
        return matches[0]

    async def _request_json(
        self,
        method: str,
        path: str,
        *,
        body: dict | None = None,
        not_found_code: str = "backend_unavailable",
    ) -> dict:
        if not self.internal_key:
            raise CatalogueToolError("configuration_error")
        try:
            base_url = httpx.URL(self.base_url)
        except (ValueError, httpx.InvalidURL) as exc:
            raise CatalogueToolError("configuration_error") from exc
        if (
            base_url.scheme not in {"http", "https"}
            or not base_url.host
            or base_url.username
            or base_url.password
            or base_url.query
            or base_url.fragment
        ):
            raise CatalogueToolError("configuration_error")

        url = base_url.copy_with(path=f"{base_url.path.rstrip('/')}{path}")
        try:
            async with httpx.AsyncClient(timeout=self.timeout_seconds) as client:
                response = await client.request(
                    method,
                    url,
                    headers={"X-SkillBridge-AI-Key": self.internal_key},
                    json=body,
                )
        except httpx.TimeoutException as exc:
            raise CatalogueToolError("backend_timeout") from exc
        except httpx.RequestError as exc:
            raise CatalogueToolError("backend_unavailable") from exc
        except httpx.InvalidURL as exc:
            raise CatalogueToolError("configuration_error") from exc

        if response.status_code == 404:
            raise CatalogueToolError(not_found_code)
        if response.status_code >= 500:
            raise CatalogueToolError("backend_unavailable")
        if not response.is_success:
            raise CatalogueToolError("backend_rejected_request")
        try:
            data = response.json()
        except ValueError as exc:
            raise CatalogueToolError("invalid_backend_response") from exc
        if not isinstance(data, dict):
            raise CatalogueToolError("invalid_backend_response")
        return data


@dataclass(frozen=True)
class ToolExecutionResult:
    data: dict
    sources: list[CatalogueMatch]


ToolHandler = Callable[
    [CatalogueRetriever, BaseModel],
    Awaitable[ToolExecutionResult],
]


@dataclass(frozen=True)
class ToolDefinition:
    arguments: type[ToolArguments]
    description: str
    handler: ToolHandler
    timeout_env: str
    default_timeout_seconds: float = 5


async def _search_handler(
    retriever: CatalogueRetriever,
    arguments: BaseModel,
) -> ToolExecutionResult:
    params = cast(SearchCatalogueArgs, arguments)
    matches = await retriever.search(params.query, params.limit)
    return ToolExecutionResult(
        data={"matches": [match.model_dump() for match in matches]},
        sources=matches,
    )


async def _get_course_handler(
    retriever: CatalogueRetriever,
    arguments: BaseModel,
) -> ToolExecutionResult:
    params = cast(GetCourseArgs, arguments)
    course = await retriever.get_course(params.id)
    if course is None:
        return ToolExecutionResult(data={"error": "not_found"}, sources=[])
    return ToolExecutionResult(data={"course": course.model_dump()}, sources=[course])


TOOL_REGISTRY = {
    "search_catalogue": ToolDefinition(
        arguments=SearchCatalogueArgs,
        description="Find relevant catalogue entries by keyword. Limit results to five.",
        handler=_search_handler,
        timeout_env="AI_SEARCH_CATALOGUE_TIMEOUT_SECONDS",
    ),
    "get_course": ToolDefinition(
        arguments=GetCourseArgs,
        description="Retrieve one catalogue course by its exact ID.",
        handler=_get_course_handler,
        timeout_env="AI_GET_COURSE_TIMEOUT_SECONDS",
    ),
}


def tool_schemas() -> list[dict]:
    return [
        {
            "type": "function",
            "function": {
                "name": name,
                "description": definition.description,
                "parameters": definition.arguments.model_json_schema(),
            },
        }
        for name, definition in TOOL_REGISTRY.items()
    ]


def create_catalogue_retriever(
    context: list[CatalogueMatch],
    base_url: str,
    internal_key: str,
    timeout_seconds: float,
) -> CatalogueRetriever:
    if base_url:
        return BackendCatalogueRetriever(base_url, internal_key, timeout_seconds)
    return ContextCatalogueRetriever(context)


def configured_tool_timeouts() -> dict[str, float]:
    timeouts = {}
    for name, definition in TOOL_REGISTRY.items():
        try:
            timeout_seconds = float(
                os.getenv(
                    definition.timeout_env,
                    str(definition.default_timeout_seconds),
                )
            )
        except ValueError as exc:
            raise RuntimeError(f"{definition.timeout_env} must be a number.") from exc
        if not 0 < timeout_seconds <= 60:
            raise RuntimeError(f"{definition.timeout_env} must be between 0 and 60.")
        timeouts[name] = timeout_seconds
    return timeouts


async def execute_tool(
    name: str,
    arguments: object,
    retriever: CatalogueRetriever,
    timeout_seconds: float,
) -> ToolExecutionResult:
    definition = TOOL_REGISTRY.get(name)
    if definition is None:
        return ToolExecutionResult(data={"error": "unknown_tool"}, sources=[])
    if not isinstance(arguments, dict):
        return ToolExecutionResult(data={"error": "invalid_arguments"}, sources=[])

    try:
        validated_arguments = definition.arguments.model_validate(arguments)
    except ValidationError:
        return ToolExecutionResult(data={"error": "invalid_arguments"}, sources=[])

    try:
        return await asyncio.wait_for(
            definition.handler(retriever, validated_arguments),
            timeout=timeout_seconds,
        )
    except asyncio.TimeoutError:
        return ToolExecutionResult(data={"error": "tool_timeout"}, sources=[])
    except CatalogueToolError as exc:
        return ToolExecutionResult(data={"error": exc.code}, sources=[])


def _parse_matches(values: list[object]) -> list[CatalogueMatch]:
    try:
        return [CatalogueMatch.model_validate(value) for value in values]
    except ValidationError as exc:
        raise CatalogueToolError("invalid_backend_response") from exc


def _terms(value: str) -> set[str]:
    return set(re.findall(r"\w+", value.casefold()))
