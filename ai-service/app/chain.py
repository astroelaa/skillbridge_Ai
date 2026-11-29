import asyncio
import json
import os
import re
from pathlib import Path
from typing import Callable, Optional

from dotenv import load_dotenv
from langchain_core.prompts import ChatPromptTemplate
from langchain_google_genai import ChatGoogleGenerativeAI

from app.schemas import LearningSupportRequest, LearningSupportResponse

load_dotenv(Path(__file__).resolve().parents[1] / ".env")

SYSTEM_PROMPT = (
    "You are the SkillBridge read-only learning assistant. "
    "Provide clear, accurate educational guidance for the requested skill, level, and goal. "
    "Never claim to create sessions, requests, payments, or notifications. "
    "Respond strictly as valid JSON with keys: "
    '"explanation" (string), "nextSteps" (array of strings), and "exercises" (array of strings).'
)


class AiProviderError(Exception):
    pass


class AiServiceUnavailableError(Exception):
    pass


def validate_config() -> tuple[str, str]:
    api_key = os.getenv("GEMINI_API_KEY", "").strip()
    if not api_key:
        raise RuntimeError("GEMINI_API_KEY is missing.")
    model = os.getenv("GEMINI_MODEL", "").strip()
    if not model:
        raise RuntimeError("GEMINI_MODEL is missing.")
    return api_key, model


def build_llm():
    api_key = os.getenv("GEMINI_API_KEY", "").strip()
    model = os.getenv("GEMINI_MODEL", "").strip()
    if not api_key or not model:
        raise AiServiceUnavailableError("AI service is unavailable.")
    return ChatGoogleGenerativeAI(
        model=model,
        google_api_key=api_key,
        temperature=0.3,
        max_retries=0,
    )


def _extract_json(text: str) -> dict:
    cleaned = text.strip()
    fence_match = re.match(r"^```(?:json)?\s*(.*?)\s*```$", cleaned, re.DOTALL)
    if fence_match:
        cleaned = fence_match.group(1).strip()
    return json.loads(cleaned)


async def generate_learning_support(
    req: LearningSupportRequest,
    llm_factory: Optional[Callable[[], object]] = None,
) -> LearningSupportResponse:
    factory = llm_factory or build_llm
    timeout_seconds = float(os.getenv("AI_TIMEOUT_SECONDS", "30"))
    prompt = ChatPromptTemplate.from_messages(
        [
            ("system", SYSTEM_PROMPT),
            (
                "human",
                "Skill: {skill}\nLevel: {level}\nGoal: {goal}\nQuestion: {question}",
            ),
        ]
    )
    messages = prompt.format_messages(
        skill=req.skill,
        level=req.level,
        goal=req.goal,
        question=req.question or "Provide an overview and starter plan.",
    )
    try:
        llm = factory()
        raw = await asyncio.wait_for(llm.ainvoke(messages), timeout=timeout_seconds)
        content = raw.content if hasattr(raw, "content") else str(raw)
        if isinstance(content, list):
            content = "".join(
                part.get("text", "") if isinstance(part, dict) else str(part)
                for part in content
            )
        parsed = _extract_json(content)
        return LearningSupportResponse(**parsed)
    except AiServiceUnavailableError:
        raise
    except Exception as exc:
        raise AiProviderError("AI provider failed to generate a response.") from exc
