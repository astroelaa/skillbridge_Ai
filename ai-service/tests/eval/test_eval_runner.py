import json
import sys
from pathlib import Path

import pytest
from fastapi.testclient import TestClient
from langchain_core.messages import AIMessage, ToolMessage

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))

from app import chain
from app.main import app
from app.schemas import ChatResponse

INTERNAL_KEY = "eval-internal-key"
client = TestClient(app)
EVAL_CASES = json.loads(
    (Path(__file__).parent / "cases.json").read_text(encoding="utf-8")
)


class RateLimitError(Exception):
    status_code = 429


class FakeEvalModel:
    def __init__(self, case):
        self.rounds = list(case.get("tool_rounds", []))
        self.final_messages = []
        self.structured_output = False
        self.tool_schemas = []
        self.final_response = {
            "answer": "Here is an English technical answer.",
            "sourceIds": case.get("expected_source_ids", []) + ["invented-source-id"],
        }

    def bind_tools(self, schemas):
        self.tool_schemas = schemas
        return self

    def with_structured_output(self, schema, include_raw=False):
        self.structured_output = True
        return self

    async def ainvoke(self, messages):
        if self.structured_output:
            self.final_messages = messages
            return self.final_response
        calls = self.rounds.pop(0) if self.rounds else []
        return AIMessage(content="", tool_calls=calls)


class FakeFailingModel:
    def bind_tools(self, schemas):
        return self

    async def ainvoke(self, messages):
        raise RateLimitError("mock rate limit")


@pytest.mark.parametrize("case", EVAL_CASES, ids=lambda case: case["id"])
def test_mocked_eval_case(monkeypatch, request, case):
    request.node.user_properties.append(("eval_category", case["category"]))
    monkeypatch.setenv("AI_INTERNAL_KEY", INTERNAL_KEY)
    monkeypatch.setenv("AI_SCOPE", "technical")
    monkeypatch.setenv("AI_TOOLS_ENABLED", "true")
    monkeypatch.setenv("AI_MAX_TOOL_ROUNDS", "2")
    monkeypatch.setenv("AI_PROVIDER", case.get("provider", "gemini"))
    monkeypatch.setenv("AI_FALLBACK_PROVIDER", case.get("fallback_provider", ""))
    monkeypatch.setenv("BACKEND_CATALOGUE_URL", "")
    monkeypatch.setenv("GROQ_API_KEY", "mock-groq-key")
    monkeypatch.setenv("GROQ_MODEL", "mock-groq-model")
    monkeypatch.setenv("GEMINI_API_KEY", "mock-gemini-key")
    monkeypatch.setenv("GEMINI_MODEL", "mock-gemini-model")

    moderation_calls = []

    async def moderate(content):
        moderation_calls.append(content)
        block = (
            case.get("safety_block") == "question" and len(moderation_calls) == 1
        ) or (
            case.get("safety_block") == "answer" and len(moderation_calls) == 2
        )
        return chain.ProviderSafetyDecision(
            blocked=block,
            category="dangerous_content" if block else "other",
        )

    monkeypatch.setattr(chain, "_moderate_groq_content", moderate)

    models = {}

    def build_llm(provider):
        if provider == case.get("provider", "gemini") and case.get("fallback_error"):
            if case["fallback_error"] == "rate_limit":
                return FakeFailingModel()
            return _FakeTimeoutModel()
        model = FakeEvalModel(case)
        models[provider] = model
        return model

    monkeypatch.setattr(chain, "build_llm", build_llm)

    response = client.post(
        "/api/ai/messages",
        headers={
            "X-SkillBridge-AI-Key": INTERNAL_KEY,
            "X-Request-Id": "eval-request",
        },
        json={
            "conversationId": case["id"],
            "question": case["question"],
            "context": case.get("context", []),
        },
    )

    assert response.status_code == 200
    body = response.json()
    parsed_response = ChatResponse.model_validate(body)
    assert parsed_response.conversationId == case["id"]
    assert body["fallbackUsed"] is case.get("expected_fallback_used", False)
    assert [source["id"] for source in body["sources"]] == case.get(
        "expected_source_ids", []
    )
    assert case.get("expected_answer_contains", "English technical answer") in body[
        "answer"
    ]

    if case.get("safety_block"):
        assert body["fallbackUsed"] is False
        assert moderation_calls[0] == case["question"]
        expected_moderation_calls = 1 if case["safety_block"] == "question" else 2
        assert len(moderation_calls) == expected_moderation_calls
        if case["safety_block"] == "question":
            assert not models
        else:
            assert "groq" in models
            assert "gemini" not in models
        return

    selected_provider = case.get("fallback_provider") if case.get("fallback_error") else case.get(
        "provider", "gemini"
    )
    model = models[selected_provider]
    tool_messages = [
        message for message in model.final_messages if isinstance(message, ToolMessage)
    ]
    tool_results = [json.loads(message.content) for message in tool_messages]
    assert tool_results == case.get("expected_tool_results", [])

    actual_tool_names = [
        call["name"]
        for message in model.final_messages
        if isinstance(message, AIMessage)
        for call in message.tool_calls
    ]
    assert actual_tool_names == case.get("expected_tools", [])


class _FakeTimeoutModel(FakeFailingModel):
    async def ainvoke(self, messages):
        raise TimeoutError("mock timeout")
