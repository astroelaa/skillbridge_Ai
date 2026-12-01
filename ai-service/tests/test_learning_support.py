import asyncio
import json
import logging
import re
import sys
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app import chain
from app.main import app

client = TestClient(app)
INTERNAL_KEY = "test-internal-key"
REQUEST_ID = "11111111-2222-4333-8444-555555555555"


@pytest.fixture(autouse=True)
def configure_internal_key(monkeypatch):
    monkeypatch.setenv("AI_INTERNAL_KEY", INTERNAL_KEY)


def post_learning_support(payload, internal_key=INTERNAL_KEY):
    headers = {"X-Request-Id": REQUEST_ID}
    if internal_key is not None:
        headers["X-SkillBridge-AI-Key"] = internal_key
    return client.post("/api/ai/learning-support", headers=headers, json=payload)


class FakeMessage:
    def __init__(self, content: str):
        self.content = content


class FakeLlmSuccess:
    def __init__(self):
        self.captured_messages = None

    async def ainvoke(self, messages):
        self.captured_messages = messages
        return FakeMessage(
            json.dumps(
                {
                    "explanation": "Start with components, props, and state.",
                    "nextSteps": ["Build a counter component", "Learn useEffect"],
                    "exercises": ["Create a todo list", "Fetch mock data"],
                }
            )
        )


class FakeLlmFailure:
    async def ainvoke(self, messages):
        raise RuntimeError(
            "upstream secret-key-123 question-marker answer-marker provider-request-marker failure"
        )


class FakeLlmTimeout:
    async def ainvoke(self, messages):
        await asyncio.sleep(0.2)
        return FakeMessage("{}")


class FakeLlmQuotaError:
    async def ainvoke(self, messages):
        raise RuntimeError("429 ResourceExhausted: quota exceeded")


def test_health_does_not_require_internal_key(monkeypatch):
    monkeypatch.delenv("AI_INTERNAL_KEY", raising=False)
    res = client.get("/health")
    assert res.status_code == 200
    assert res.json() == {"status": "ok"}


def test_correct_internal_key_allows_learning_support(monkeypatch):
    fake = FakeLlmSuccess()
    monkeypatch.setattr(chain, "build_llm", lambda: fake)
    res = post_learning_support(
        {
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
            "question": "How does useState work?",
        }
    )
    assert res.status_code == 200
    body = res.json()
    assert body["explanation"] == "Start with components, props, and state."
    assert len(body["nextSteps"]) == 2
    assert len(body["exercises"]) == 2
    assert fake.captured_messages is not None


def test_invalid_fields_returns_400():
    res = post_learning_support(
        {
            "skill": "   ",
            "level": "EXPERT",
            "goal": "Learn React",
        }
    )
    assert res.status_code == 400
    assert res.json()["error"] == "INVALID_FIELDS"


def test_missing_api_key_returns_503(monkeypatch):
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    res = post_learning_support(
        {
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        }
    )
    assert res.status_code == 503
    assert res.json()["error"] == "AI_SERVICE_UNAVAILABLE"


def test_missing_internal_key_configuration_returns_503(monkeypatch):
    monkeypatch.delenv("AI_INTERNAL_KEY", raising=False)
    res = post_learning_support(
        {
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        }
    )
    assert res.status_code == 503
    assert res.json() == {
        "error": "AI_SERVICE_UNAVAILABLE",
        "message": "AI service is unavailable.",
    }


def test_missing_internal_key_header_returns_503():
    res = post_learning_support(
        {
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        },
        internal_key=None,
    )
    assert res.status_code == 503
    assert res.json()["error"] == "AI_SERVICE_UNAVAILABLE"


def test_wrong_internal_key_header_returns_503():
    res = post_learning_support(
        {
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        },
        internal_key="wrong-internal-key",
    )
    assert res.status_code == 503
    assert res.json()["error"] == "AI_SERVICE_UNAVAILABLE"


def test_provider_failure_returns_502_without_leaking(monkeypatch, caplog):
    monkeypatch.setattr(chain, "build_llm", lambda: FakeLlmFailure())
    monkeypatch.setenv("GEMINI_MODEL", "test-model")
    with caplog.at_level(logging.INFO, logger="app.main"):
        res = post_learning_support(
            {
                "skill": "React",
                "level": "BEGINNER",
                "goal": "Learn React fundamentals",
                "question": "question-marker",
            }
        )
    assert res.status_code == 502
    body = res.json()
    assert body["error"] == "AI_PROVIDER_ERROR"
    assert "secret-key-123" not in json.dumps(body)
    logs = [record.getMessage() for record in caplog.records if record.name == "app.main"]
    assert len(logs) == 1
    assert re.fullmatch(
        rf"ai_request requestId={REQUEST_ID} outcome=AI005 model=test-model latencyMs=\d+",
        logs[0],
    )
    assert all(
        marker not in logs[0]
        for marker in (
            "question-marker",
            "answer-marker",
            "provider-request-marker",
            "secret-key-123",
            INTERNAL_KEY,
        )
    )


def test_provider_timeout_returns_502(monkeypatch):
    monkeypatch.setenv("AI_TIMEOUT_SECONDS", "0.05")
    monkeypatch.setattr(chain, "build_llm", lambda: FakeLlmTimeout())
    res = post_learning_support(
        {
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        }
    )
    assert res.status_code == 502
    assert res.json()["error"] == "AI_PROVIDER_ERROR"


def test_gemini_429_quota_error_returns_502(monkeypatch):
    monkeypatch.setattr(chain, "build_llm", lambda: FakeLlmQuotaError())
    res = post_learning_support(
        {
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        }
    )
    assert res.status_code == 502
    assert res.json()["error"] == "AI_PROVIDER_ERROR"


def test_startup_fails_when_model_missing(monkeypatch):
    monkeypatch.setenv("GEMINI_API_KEY", "test-key")
    monkeypatch.delenv("GEMINI_MODEL", raising=False)
    try:
        chain.validate_config()
        assert False
    except RuntimeError as exc:
        assert "GEMINI_MODEL" in str(exc)
        assert "test-key" not in str(exc)


def test_system_prompt_stays_on_learning_only():
    prompt = chain.SYSTEM_PROMPT.lower()
    assert "learning" in prompt
    assert "read-only" in prompt
    assert "never claim to create sessions, requests, payments, or notifications" in prompt


def test_build_llm_disables_excessive_retries(monkeypatch):
    monkeypatch.setenv("GEMINI_API_KEY", "test-key")
    monkeypatch.setenv("GEMINI_MODEL", "gemini-3-flash-preview")
    llm = chain.build_llm()
    assert llm.max_retries <= 1
