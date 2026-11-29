from typing import Literal, Optional
from pydantic import BaseModel, Field, field_validator

Level = Literal["BEGINNER", "INTERMEDIATE", "ADVANCED"]


class LearningSupportRequest(BaseModel):
    skill: str = Field(min_length=1, max_length=120)
    level: Level
    goal: str = Field(min_length=1, max_length=300)
    question: Optional[str] = Field(default=None, max_length=2000)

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
    explanation: str
    nextSteps: list[str]
    exercises: list[str]


class ErrorResponse(BaseModel):
    error: str
    message: str
