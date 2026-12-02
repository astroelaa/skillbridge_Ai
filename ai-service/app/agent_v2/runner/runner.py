"""Agent construction and event streaming for agent_v2."""

from __future__ import annotations

import os
from uuid import uuid4
from collections.abc import Iterator
from pathlib import Path
from typing import Any

from dotenv import load_dotenv
from langchain.chat_models import init_chat_model
from deepagents import (
    GeneralPurposeSubagentProfile,
    HarnessProfile,
    create_deep_agent,
    register_harness_profile,
)
from langgraph.checkpoint.memory import MemorySaver

from app.agent_v2.prompts.system_prompt import SystemPrompt
from app.agent_v2.tools.search_tools import TavilySearch


AI_SERVICE_ROOT = Path(__file__).resolve().parents[3]
load_dotenv(AI_SERVICE_ROOT / ".env")
SYSTEM_PROMPT = SystemPrompt.get_prompt()

model = init_chat_model(
    model="groq:openai/gpt-oss-120b",
    api_key=os.getenv("GROQ_API_KEY"),
    temperature=0.3,
    max_retries=0,
    reasoning_effort="low",
)

register_harness_profile(
    "groq",
    HarnessProfile(
        general_purpose_subagent=GeneralPurposeSubagentProfile(enabled=False),
    ),
)

checkpointer = MemorySaver()
agent = create_deep_agent(
    model=model,
    tools=TavilySearch.get_tools(),
    subagents=[],
    checkpointer=checkpointer,
    system_prompt=SYSTEM_PROMPT,
)


def stream_question(question: str, chat_id: str) -> Iterator[dict[str, Any]]:
    """Yield user-facing events from the v3 message and tool-call projections."""
    yield {"type": "system_prompt", "prompt": SYSTEM_PROMPT}
    yield {"type": "model_start"}

    stream = agent.stream_events(
        {"messages": [{"role": "user", "content": question}]},
        config={"configurable": {"thread_id": chat_id}},
        version="v3",
    )

    for projection, item in stream.interleave("messages", "tool_calls"):
        if projection == "messages":
            for delta in item.text:
                if delta:
                    yield {"type": "text_delta", "text": str(delta)}
            continue

        call_id = str(
            getattr(item, "call_id", None)
            or getattr(item, "id", None)
            or getattr(item, "tool_call_id", None)
            or uuid4()
        )
        yield {
            "type": "tool_start",
            "call_id": call_id,
            "tool_name": item.tool_name,
            "input": item.input,
        }

        try:
            # Consume output deltas so the tool projection advances to completion.
            for delta in item.output_deltas:
                yield {"type": "tool_output_delta", "call_id": call_id, "delta": delta}
            output = item.output
            error = item.error
        except Exception as exc:
            output = None
            error = str(exc)
        yield {
            "type": "tool_end",
            "call_id": call_id,
            "tool_name": item.tool_name,
            "output": output,
            "error": error,
        }


