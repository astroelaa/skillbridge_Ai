"""Local FastAPI server and reference UI for agent_v2."""

from __future__ import annotations

import json
import logging
import threading
from datetime import datetime, timezone
from pathlib import Path
from typing import Any
from uuid import uuid4

from fastapi import FastAPI, HTTPException
from fastapi.responses import FileResponse, StreamingResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

from app.agent_v2.runner.runner import stream_question


logger = logging.getLogger(__name__)
AGENT_V2_DIR = Path(__file__).resolve().parent
WEB_DIR = AGENT_V2_DIR / "web"
CHATS: dict[str, dict[str, Any]] = {}
CHATS_LOCK = threading.RLock()

app = FastAPI(title="SkillBridge agent_v2 local runner", version="1.0.0")
app.mount("/static", StaticFiles(directory=WEB_DIR), name="static")


class SendMessageRequest(BaseModel):
    question: str = Field(min_length=1, max_length=4000)


def _now() -> str:
    return datetime.now(timezone.utc).isoformat()


def _public_chat(chat: dict[str, Any], include_messages: bool = False) -> dict[str, Any]:
    result = {
        "id": chat["id"],
        "title": chat["title"],
        "createdAt": chat["createdAt"],
        "updatedAt": chat["updatedAt"],
    }
    if include_messages:
        result["messages"] = chat["messages"]
    return result


def _json_default(value: Any) -> Any:
    if hasattr(value, "model_dump"):
        return value.model_dump(mode="json")
    if hasattr(value, "dict"):
        return value.dict()
    return str(value)


def _json_safe(value: Any) -> Any:
    return json.loads(json.dumps(value, ensure_ascii=False, default=_json_default))


def _preview_text(value: Any) -> str:
    if isinstance(value, str):
        return value
    return json.dumps(value, ensure_ascii=False, default=_json_default)


def _sse(event_name: str, payload: Any) -> str:
    data = json.dumps(payload, ensure_ascii=False, separators=(",", ":"), default=_json_default)
    return f"event: {event_name}\ndata: {data}\n\n"


def _get_chat(chat_id: str) -> dict[str, Any]:
    with CHATS_LOCK:
        chat = CHATS.get(chat_id)
    if chat is None:
        raise HTTPException(status_code=404, detail="Chat not found.")
    return chat


@app.get("/", include_in_schema=False)
def index() -> FileResponse:
    return FileResponse(WEB_DIR / "index.html")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.get("/api/v1/chats")
def list_chats() -> list[dict[str, Any]]:
    with CHATS_LOCK:
        chats = sorted(CHATS.values(), key=lambda item: item["updatedAt"], reverse=True)
        return [_public_chat(chat) for chat in chats]


@app.post("/api/v1/chats", status_code=201)
def create_chat() -> dict[str, Any]:
    now = _now()
    chat_id = str(uuid4())
    chat = {
        "id": chat_id,
        "title": "محادثة جديدة",
        "createdAt": now,
        "updatedAt": now,
        "messages": [],
    }
    with CHATS_LOCK:
        CHATS[chat_id] = chat
    return _public_chat(chat, include_messages=True)


@app.get("/api/v1/chats/{chat_id}")
def get_chat(chat_id: str) -> dict[str, Any]:
    return _public_chat(_get_chat(chat_id), include_messages=True)


@app.delete("/api/v1/chats/{chat_id}", status_code=204)
def delete_chat(chat_id: str) -> None:
    with CHATS_LOCK:
        if CHATS.pop(chat_id, None) is None:
            raise HTTPException(status_code=404, detail="Chat not found.")


@app.post("/api/v1/chats/{chat_id}/messages/stream")
def stream_message(chat_id: str, request: SendMessageRequest) -> StreamingResponse:
    chat = _get_chat(chat_id)
    question = request.question.strip()
    if not question:
        raise HTTPException(status_code=422, detail="Question must not be blank.")

    now = _now()
    user_message = {"id": str(uuid4()), "role": "user", "content": question, "createdAt": now}
    assistant_message = {
        "id": str(uuid4()),
        "role": "assistant",
        "content": "",
        "createdAt": now,
        "status": "streaming",
        "steps": [],
    }
    with CHATS_LOCK:
        if not chat["messages"]:
            chat["title"] = question[:48] + ("…" if len(question) > 48 else "")
        chat["messages"].extend((user_message, assistant_message))
        chat["updatedAt"] = now

    def generate_events():
        try:
            for agent_event in stream_question(question, chat_id):
                event = _json_safe(agent_event)
                yield _sse("agent_event", event)

                event_type = event.get("type")
                if event_type == "text_delta":
                    with CHATS_LOCK:
                        assistant_message["content"] += event["text"]
                        chat["updatedAt"] = _now()
                    yield _sse("text_delta", {"text": event["text"]})
                elif event_type == "system_prompt":
                    step = {**event, "id": "system-prompt"}
                    with CHATS_LOCK:
                        assistant_message["steps"].append(step)
                    yield _sse("agent_step", step)
                elif event_type == "model_start":
                    step = {**event, "id": "model-start", "status": "running"}
                    with CHATS_LOCK:
                        assistant_message["steps"].append(step)
                    yield _sse("agent_step", step)
                elif event_type == "tool_start":
                    step = {**event, "status": "running", "outputPreview": ""}
                    with CHATS_LOCK:
                        assistant_message["steps"].append(step)
                    yield _sse("agent_step", step)
                elif event_type == "tool_output_delta":
                    call_id = event.get("call_id")
                    delta = _preview_text(event.get("delta"))
                    with CHATS_LOCK:
                        step = next(
                            (item for item in reversed(assistant_message["steps"])
                             if item.get("type") == "tool_start" and item.get("call_id") == call_id),
                            None,
                        )
                        if step is not None:
                            step["outputPreview"] += delta
                    yield _sse("agent_step", {**event, "delta": delta})
                elif event_type == "tool_end":
                    call_id = event.get("call_id")
                    with CHATS_LOCK:
                        step = next(
                            (item for item in reversed(assistant_message["steps"])
                             if item.get("type") == "tool_start" and item.get("call_id") == call_id),
                            None,
                        )
                        if step is not None:
                            step.update({
                                "status": "error" if event.get("error") else "complete",
                                "output": event.get("output"),
                                "error": event.get("error"),
                            })
                    yield _sse("agent_step", event)

            with CHATS_LOCK:
                assistant_message["status"] = "complete"
                for step in assistant_message["steps"]:
                    if step.get("type") == "model_start":
                        step["status"] = "complete"
                chat["updatedAt"] = _now()
            yield _sse("agent_step", {"id": "model-start", "type": "model_start", "status": "complete"})
            yield _sse("done", {"chatId": chat_id, "messageId": assistant_message["id"]})
        except Exception as exc:
            logger.exception("agent_v2 stream failed (%s)", type(exc).__name__)
            with CHATS_LOCK:
                assistant_message["status"] = "error"
                for step in assistant_message["steps"]:
                    if step.get("type") == "model_start":
                        step["status"] = "error"
                chat["updatedAt"] = _now()
            yield _sse("agent_step", {"id": "model-start", "type": "model_start", "status": "error"})
            yield _sse("error", {"message": "تعذر إكمال الرد. راجع سجل الخادم."})

    return StreamingResponse(
        generate_events(),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"},
    )
