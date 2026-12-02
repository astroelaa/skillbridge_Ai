# Agent v2 local reference

This folder is a standalone prototype for the agent, its local FastAPI endpoints, and a small reference chat UI. The UI is for development and review; the frontend team can use the API contract later when integrating the agent into the main application.

## Isolated environment

From `ai-service` in PowerShell:

```powershell
py -3 -m venv app\agent_v2\.venv
.\app\agent_v2\.venv\Scripts\python.exe -m pip install -r app\agent_v2\requirements.txt
.\app\agent_v2\.venv\Scripts\python.exe -m pip freeze | Set-Content app\agent_v2\requirements.lock
```

The runner reads model and tool credentials from `ai-service/.env`. It does not copy secrets into this folder.

## Run the local reference server

From `ai-service`:

```powershell
.\app\agent_v2\.venv\Scripts\python.exe -m uvicorn app.agent_v2.server:app --host 127.0.0.1 --port 8090
```

Open <http://127.0.0.1:8090>. The frontend is served by this FastAPI app, so its requests stay same-origin.

## HTTP API

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/health` | Local server health |
| `GET` | `/api/v1/chats` | List chats in this server process |
| `POST` | `/api/v1/chats` | Create a chat/thread |
| `GET` | `/api/v1/chats/{chat_id}` | Read a chat transcript |
| `DELETE` | `/api/v1/chats/{chat_id}` | Delete a chat |
| `POST` | `/api/v1/chats/{chat_id}/messages/stream` | Submit a question and receive Server-Sent Events |

The stream uses LangChain v3 message and tool-call projections. It emits `agent_event` for the normalized event feed, `agent_step` for visible agent activity (the configured system prompt, model start, tool inputs, streamed tool output, and final tool result), and `text_delta` for answer tokens, followed by `done` or `error`. Steps are also saved on each assistant message so the reference UI can show them when reopening a chat. Chat metadata and transcripts are held in memory for this local reference server.
