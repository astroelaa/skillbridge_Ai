import hmac
import logging
import os
import time
from uuid import UUID, uuid4
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.chain import (
    AiProviderError,
    AiServiceUnavailableError,
    configured_model_name,
    generate_chat_response,
    generate_learning_support,
    validate_config,
)
from app.schemas import (
    ChatRequest,
    ChatResponse,
    ErrorResponse,
    LearningSupportRequest,
    LearningSupportResponse,
)

logger = logging.getLogger(__name__)
PROTECTED_PATHS = {"/api/ai/learning-support", "/api/ai/messages"}


@asynccontextmanager
async def lifespan(_: FastAPI):
    validate_config()
    yield


app = FastAPI(title="SkillBridge AI Service", lifespan=lifespan)


def internal_key_is_valid(provided_key: str | None) -> bool:
    expected_key = os.getenv("AI_INTERNAL_KEY", "")
    if not expected_key or not provided_key:
        return False
    return hmac.compare_digest(expected_key.encode("utf-8"), provided_key.encode("utf-8"))


def unavailable_response():
    return JSONResponse(
        status_code=503,
        content=ErrorResponse(
            error="AI_SERVICE_UNAVAILABLE",
            message="AI service is unavailable.",
        ).model_dump(),
    )


def safe_provider_label() -> str:
    provider = os.getenv("AI_PROVIDER", "groq").strip().lower() or "groq"
    return provider if provider in {"gemini", "groq"} else "invalid"


@app.middleware("http")
async def protect_and_log_ai_requests(request: Request, call_next):
    supplied_request_id = request.headers.get("X-Request-Id", "")
    try:
        request_id = str(UUID(supplied_request_id))
    except ValueError:
        request_id = str(uuid4())

    request.state.request_id = request_id
    started_at = time.perf_counter()
    provider = safe_provider_label()
    request.state.ai_diagnostics = {
        "provider": provider,
        "model": configured_model_name(provider),
        "tools": "[]",
        "rounds": 0,
        "fallbackUsed": 0,
        "safetyCategory": "-",
    }
    outcome = "AI007"
    try:
        if request.url.path in PROTECTED_PATHS and not internal_key_is_valid(
            request.headers.get("X-SkillBridge-AI-Key")
        ):
            response = unavailable_response()
        else:
            response = await call_next(request)

        if response.status_code < 400:
            outcome = "ok"
        elif response.status_code == 400:
            outcome = "AI001"
        elif response.status_code == 502:
            outcome = "AI005"
        elif response.status_code == 503:
            outcome = "AI006"
        return response
    finally:
        diagnostics = getattr(request.state, "ai_diagnostics", None) or {}
        logger.info(
            "ai_request requestId=%s outcome=%s provider=%s model=%s tools=%s rounds=%s latencyMs=%d providerMs=%s providerClass=%s providerStatus=%s providerCode=%s fallbackUsed=%s safetyCategory=%s",
            request_id,
            outcome,
            diagnostics.get("provider", provider),
            diagnostics.get("model", "-"),
            diagnostics.get("tools", "[]"),
            diagnostics.get("rounds", 0),
            int((time.perf_counter() - started_at) * 1000),
            diagnostics.get("providerMs", "-"),
            diagnostics.get("providerClass", "-"),
            diagnostics.get("providerStatus", "-"),
            diagnostics.get("providerCode", "-"),
            diagnostics.get("fallbackUsed", 0),
            diagnostics.get("safetyCategory", "-"),
        )


@app.exception_handler(RequestValidationError)
async def validation_exception_handler(_, __):
    return JSONResponse(
        status_code=400,
        content=ErrorResponse(
            error="INVALID_FIELDS",
            message="Invalid request fields.",
        ).model_dump(),
    )


@app.get("/health")
async def health():
    return {"status": "ok"}


@app.post("/api/ai/learning-support", response_model=LearningSupportResponse)
async def learning_support(req: LearningSupportRequest, request: Request):
    try:
        return await generate_learning_support(
            req,
            diagnostics_callback=lambda diagnostics: setattr(
                request.state, "ai_diagnostics", diagnostics
            ),
            request_id=request.state.request_id,
        )
    except AiServiceUnavailableError:
        return unavailable_response()
    except AiProviderError:
        return JSONResponse(
            status_code=502,
            content=ErrorResponse(
                error="AI_PROVIDER_ERROR",
                message="AI provider error.",
            ).model_dump(),
        )


@app.post("/api/ai/messages", response_model=ChatResponse)
async def chat_messages(req: ChatRequest, request: Request):
    try:
        return await generate_chat_response(
            req,
            request_id=request.state.request_id,
            diagnostics_callback=lambda diagnostics: setattr(
                request.state, "ai_diagnostics", diagnostics
            ),
        )
    except AiServiceUnavailableError:
        return unavailable_response()
    except AiProviderError:
        return JSONResponse(
            status_code=502,
            content=ErrorResponse(
                error="AI_PROVIDER_ERROR",
                message="AI provider error.",
            ).model_dump(),
        )
