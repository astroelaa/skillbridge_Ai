import json
from typing import Literal, Optional

from pydantic import BaseModel, Field, field_validator, model_validator

Level = Literal["BEGINNER", "INTERMEDIATE", "ADVANCED"]
ContextCategory = Literal["skills", "requests", "sessions", "wallet"]
ChatRole = Literal["user", "assistant"]


class MemberContextBlock(BaseModel):
    category: ContextCategory
    content: str = Field(min_length=2, max_length=4000)

    @field_validator("content")
    @classmethod
    def require_expected_json_shape(cls, value: str, info) -> str:
        try:
            parsed = json.loads(value)
        except json.JSONDecodeError as exc:
            raise ValueError("context content must be valid JSON") from exc

        expected_type = dict if info.data.get("category") == "wallet" else list
        if not isinstance(parsed, expected_type):
            raise ValueError("context content has an invalid shape")
        return value


class LearningSupportRequest(BaseModel):
    skill: str = Field(min_length=1, max_length=120)
    level: Level
    goal: str = Field(min_length=1, max_length=300)
    question: Optional[str] = Field(default=None, max_length=2000)
    context: list[MemberContextBlock] = Field(default_factory=list, max_length=4)

    @model_validator(mode="after")
    def validate_context_budget(self) -> "LearningSupportRequest":
        categories = [block.category for block in self.context]
        if len(categories) != len(set(categories)):
            raise ValueError("context categories must be unique")
        if sum(len(block.content) for block in self.context) > 4000:
            raise ValueError("context exceeds the allowed size")
        return self

    @field_validator("skill", "goal")
    @classmethod
    def require_non_blank(cls, value: str) -> str:
        trimmed = value.strip()
        if not trimmed:
            raise ValueError("must not be blank")
        return trimmed

    @field_validator("question")
    @classmethod
    def normalize_question(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        trimmed = value.strip()
        return trimmed if trimmed else None


class LearningSupportResponse(BaseModel):
    explanation: str = Field(min_length=1)
    workedExample: str = Field(min_length=1)
    commonMistakes: list[str] = Field(min_length=1, max_length=3)
    nextSteps: list[str] = Field(min_length=1, max_length=4)
    exercises: list[str] = Field(min_length=1, max_length=3)
    checkForUnderstanding: str = Field(min_length=1)

    @field_validator("explanation", "workedExample", "checkForUnderstanding")
    @classmethod
    def require_non_blank_text(cls, value: str) -> str:
        trimmed = value.strip()
        if not trimmed:
            raise ValueError("text must not be blank")
        return trimmed

    @field_validator("commonMistakes", "nextSteps", "exercises")
    @classmethod
    def require_non_blank_items(cls, values: list[str]) -> list[str]:
        trimmed = [value.strip() for value in values]
        if any(not value for value in trimmed):
            raise ValueError("items must not be blank")
        return trimmed


class ChatHistoryMessage(BaseModel):
    role: ChatRole
    content: str = Field(min_length=1, max_length=2000)

    @field_validator("content", mode="before")
    @classmethod
    def trim_history_content(cls, value: str) -> str:
        return value.strip()[:2000] if isinstance(value, str) else value


class CatalogueMatch(BaseModel):
    id: str = Field(min_length=1, max_length=120)
    name: str = Field(min_length=1, max_length=160)
    content: str = Field(default="", max_length=1600)

    @field_validator("id", "name", mode="before")
    @classmethod
    def trim_match_identity(cls, value: str) -> str:
        return value.strip() if isinstance(value, str) else value

    @field_validator("content", mode="before")
    @classmethod
    def truncate_match_content(cls, value: str) -> str:
        return value.strip()[:1600] if isinstance(value, str) else value


class ChatMemoryItem(BaseModel):
    key: str = Field(min_length=1, max_length=40)
    value: str = Field(min_length=1, max_length=240)

    @field_validator("key", "value", mode="before")
    @classmethod
    def trim_memory_value(cls, value: str, info) -> str:
        if not isinstance(value, str):
            return value
        value = value.strip()
        return value[:40] if info.field_name == "key" else value[:240]


class ChatRequest(BaseModel):
    conversationId: str = Field(min_length=1, max_length=128)
    question: str = Field(min_length=1, max_length=4000)
    topic: Optional[str] = Field(default=None, max_length=120)
    context: list[CatalogueMatch] = Field(default_factory=list, max_length=5)
    history: list[ChatHistoryMessage] = Field(default_factory=list, max_length=5)
    memory: list[ChatMemoryItem] = Field(default_factory=list, max_length=10)

    @field_validator("conversationId", "question", mode="before")
    @classmethod
    def trim_chat_text(cls, value: str, info) -> str:
        if not isinstance(value, str):
            return value
        trimmed = value.strip()
        max_length = 128 if info.field_name == "conversationId" else 4000
        return trimmed[:max_length]

    @field_validator("topic", mode="before")
    @classmethod
    def normalize_topic(cls, value: Optional[str]) -> Optional[str]:
        if value is None or not isinstance(value, str):
            return None
        trimmed = value.strip()
        return trimmed[:120] or None

    @field_validator("history")
    @classmethod
    def cap_history_budget(cls, history: list[ChatHistoryMessage]) -> list[ChatHistoryMessage]:
        remaining = 6000
        capped = []
        for item in history:
            if remaining <= 0:
                break
            content = item.content[:remaining]
            remaining -= len(content)
            capped.append(item.model_copy(update={"content": content}))
        return capped

    @field_validator("context")
    @classmethod
    def cap_context_budget(cls, context: list[CatalogueMatch]) -> list[CatalogueMatch]:
        remaining = 5000
        capped = []
        for item in context:
            if remaining <= 0:
                break
            content = item.content[:remaining]
            remaining -= len(content)
            capped.append(item.model_copy(update={"content": content}))
        return capped

    @model_validator(mode="before")
    @classmethod
    def cap_collection_sizes(cls, value):
        if not isinstance(value, dict):
            return value
        capped = dict(value)
        if isinstance(capped.get("history"), list):
            capped["history"] = capped["history"][:5]
        if isinstance(capped.get("context"), list):
            capped["context"] = capped["context"][:5]
        if isinstance(capped.get("memory"), list):
            capped["memory"] = capped["memory"][:10]
        return capped


class ChatModelAnswer(BaseModel):
    answer: str = Field(min_length=1, max_length=12000)
    sourceIds: list[str] = Field(default_factory=list, max_length=5)
    memoryProposals: list[ChatMemoryItem] = Field(default_factory=list, max_length=3)

    @field_validator("answer")
    @classmethod
    def require_non_blank_answer(cls, value: str) -> str:
        trimmed = value.strip()
        if not trimmed:
            raise ValueError("answer must not be blank")
        return trimmed

    @field_validator("sourceIds")
    @classmethod
    def require_unique_source_ids(cls, values: list[str]) -> list[str]:
        return list(dict.fromkeys(value.strip() for value in values if value.strip()))

    @field_validator("memoryProposals", mode="before")
    @classmethod
    def cap_memory_proposals(cls, values):
        return values[:3] if isinstance(values, list) else values


class ChatSource(BaseModel):
    id: str
    name: str


class ChatResponse(BaseModel):
    answer: str
    topic: Optional[str]
    fallbackUsed: bool
    model: str
    requestId: str
    sources: list[ChatSource]
    conversationId: str
    memoryProposals: list[ChatMemoryItem] = Field(default_factory=list, max_length=3)


class ErrorResponse(BaseModel):
    error: str
    message: str
