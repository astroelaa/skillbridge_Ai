import asyncio
import json
import sys
from pathlib import Path

from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app import chain
from app.main import app

client = TestClient(app)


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
        raise RuntimeError("upstream secret-key-123 failure")


class FakeLlmTimeout:
    async def ainvoke(self, messages):
        await asyncio.sleep(0.2)
        return FakeMessage("{}")


class FakeLlmQuotaError:
    async def ainvoke(self, messages):
        raise RuntimeError("429 ResourceExhausted: quota exceeded")


def test_health():
    res = client.get("/health")
    assert res.status_code == 200
    assert res.json() == {"status": "ok"}


def test_learning_support_success(monkeypatch):
    fake = FakeLlmSuccess()
    monkeypatch.setattr(chain, "build_llm", lambda: fake)
    res = client.post(
        "/api/ai/learning-support",
        json={
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
            "question": "How does useState work?",
        },
    )
    assert res.status_code == 200
    body = res.json()
    assert body["explanation"] == "Start with components, props, and state."
    assert len(body["nextSteps"]) == 2
    assert len(body["exercises"]) == 2
    assert fake.captured_messages is not None


def test_invalid_fields_returns_400():
    res = client.post(
        "/api/ai/learning-support",
        json={
            "skill": "   ",
            "level": "EXPERT",
            "goal": "Learn React",
        },
    )
    assert res.status_code == 400
    assert res.json()["error"] == "INVALID_FIELDS"


def test_missing_api_key_returns_503(monkeypatch):
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    res = client.post(
        "/api/ai/learning-support",
        json={
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        },
    )
    assert res.status_code == 503
    assert res.json()["error"] == "AI_SERVICE_UNAVAILABLE"


def test_provider_failure_returns_502_without_leaking(monkeypatch):
    monkeypatch.setattr(chain, "build_llm", lambda: FakeLlmFailure())
    res = client.post(
        "/api/ai/learning-support",
        json={
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        },
    )
    assert res.status_code == 502
    body = res.json()
    assert body["error"] == "AI_PROVIDER_ERROR"
    assert "secret-key-123" not in json.dumps(body)


def test_provider_timeout_returns_502(monkeypatch):
    monkeypatch.setenv("AI_TIMEOUT_SECONDS", "0.05")
    monkeypatch.setattr(chain, "build_llm", lambda: FakeLlmTimeout())
    res = client.post(
        "/api/ai/learning-support",
        json={
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        },
    )
    assert res.status_code == 502
    assert res.json()["error"] == "AI_PROVIDER_ERROR"


def test_gemini_429_quota_error_returns_502(monkeypatch):
    monkeypatch.setattr(chain, "build_llm", lambda: FakeLlmQuotaError())
    res = client.post(
        "/api/ai/learning-support",
        json={
            "skill": "React",
            "level": "BEGINNER",
            "goal": "Learn React fundamentals",
        },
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
