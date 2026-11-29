from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.chain import (
    AiProviderError,
    AiServiceUnavailableError,
    generate_learning_support,
    validate_config,
)
from app.schemas import ErrorResponse, LearningSupportRequest, LearningSupportResponse


@asynccontextmanager
async def lifespan(_: FastAPI):
    validate_config()
    yield


app = FastAPI(title="SkillBridge AI Service", lifespan=lifespan)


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
async def learning_support(req: LearningSupportRequest):
    try:
        return await generate_learning_support(req)
    except AiServiceUnavailableError:
        return JSONResponse(
            status_code=503,
            content=ErrorResponse(
                error="AI_SERVICE_UNAVAILABLE",
                message="AI service is unavailable.",
            ).model_dump(),
        )
    except AiProviderError:
        return JSONResponse(
            status_code=502,
            content=ErrorResponse(
                error="AI_PROVIDER_ERROR",
                message="AI provider error.",
            ).model_dump(),
        )
