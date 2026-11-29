import { useEffect, useMemo, useState } from "react";

import { createAiApi } from "../src/services/aiApi.js";
import { clearAccessToken, writeAccessToken } from "../src/services/authSession.js";
import { setDemoEnvironment } from "../src/services/demoMode.js";
import { configureAiApi, MESSAGE_KIND, useAiStore } from "../src/store/ai.js";

import ChatMessageStub from "./ChatMessageStub.jsx";

/*
 * The harness.
 *
 * It mounts the three deliverable modules and gives one button per state of
 * the assistant. It is DISPOSABLE: it is not part of what goes into the
 * product, and the product's own surfaces (the chat page and the floating
 * assistant) replace it.
 *
 * There is no provider configuration in this file, and there may never be
 * one: the browser only ever calls /api/ai/messages, /api/ai/status and
 * /api/ai/topics, and the base URL of THAT api is the only thing it reads
 * from the environment.
 */

/**
 * The states.
 *
 * A button does not ask anything: it PREPARES the state — the token, the
 * mode, the topic — and the composer sends the question. That keeps the
 * number of requests under the control of whoever is driving.
 */
const SCENARIOS = [
  {
    id: "demo-mode",
    label: "Demo mode",
    topic: "",
    prepare: () => {
      setDemoEnvironment({ VITE_DEMO_MODE: "true", MODE: "demo" });
      clearAccessToken();
    },
  },
  {
    id: "guest",
    label: "Guest (no token)",
    topic: "",
    prepare: () => {
      setDemoEnvironment(null);
      clearAccessToken();
    },
  },
  {
    id: "signed-in",
    label: "Signed in",
    topic: "",
    prepare: () => {
      setDemoEnvironment(null);
      writeAccessToken("sandbox-token-active");
    },
  },
  {
    id: "suspended",
    label: "Suspended member",
    topic: "suspended",
    prepare: () => {
      setDemoEnvironment(null);
      writeAccessToken("sandbox-token-suspended");
    },
  },
  {
    id: "quota",
    label: "Quota exhausted",
    topic: "quota",
    prepare: () => {
      setDemoEnvironment(null);
      writeAccessToken("sandbox-token-active");
    },
  },
  {
    id: "provider-down",
    label: "Provider down",
    topic: "provider-down",
    prepare: () => {
      setDemoEnvironment(null);
      writeAccessToken("sandbox-token-active");
    },
  },
  {
    id: "disabled",
    label: "Assistant disabled",
    topic: "disabled",
    prepare: () => {
      setDemoEnvironment(null);
      writeAccessToken("sandbox-token-active");
    },
  },
];

export default function App() {
  const [topic, setTopic] = useState("");
  const [route, setRoute] = useState("/ai-chat");
  const [panelOpen, setPanelOpen] = useState(false);

  /*
   * The client.
   *
   * The base URL is the only thing that comes from the environment, and it
   * is the base URL of THIS api — never of a provider. A refused token
   * routes to /login, exactly as the contract says.
   */
  const api = useMemo(
    () =>
      createAiApi({
        baseUrl: import.meta.env.VITE_AI_API_BASE || "http://localhost:8081/api",
        onUnauthenticated: () => setRoute("/login"),
      }),
    [],
  );

  useEffect(() => {
    configureAiApi(api);
  }, [api]);

  const messages = useAiStore((state) => state.messages);
  const loading = useAiStore((state) => state.loading);
  const error = useAiStore((state) => state.error);
  const notice = useAiStore((state) => state.notice);
  const fallbackUsed = useAiStore((state) => state.fallbackUsed);
  const prototypeNote = useAiStore((state) => state.prototypeNote);
  const prototypeBadge = useAiStore((state) => state.prototypeBadge);
  const prototypeBadgeLabel = useAiStore((state) => state.prototypeBadgeLabel);
  const ask = useAiStore((state) => state.ask);
  const reset = useAiStore((state) => state.reset);

  const prepare = (scenario) => {
    scenario.prepare();
    setTopic(scenario.topic);
    reset();
  };

  return (
    <div className="sb-harness">
      <header className="sb-harness-header">
        <h1>SkillBridge AI — sandbox harness</h1>
        <p className="sb-muted">
          Disposable harness. It mounts the three deliverable modules and gives one button per
          state. The route is <code data-testid="route">{route}</code>.
        </p>
      </header>

      <section className="sb-scenarios">
        <h2>Prepare a state</h2>
        <div className="sb-buttons">
          {SCENARIOS.map((scenario) => (
            <button
              key={scenario.id}
              type="button"
              data-testid={`scenario-${scenario.id}`}
              onClick={() => prepare(scenario)}
            >
              {scenario.label}
            </button>
          ))}
          <button type="button" data-testid="conversation-reset" onClick={() => reset()}>
            Empty the conversation
          </button>
        </div>

        <label className="sb-field">
          <span>Topic</span>
          <input
            data-testid="topic-input"
            value={topic}
            onChange={(event) => setTopic(event.target.value)}
            placeholder="the topic the person is in"
          />
        </label>
      </section>

      <div className="sb-surfaces">
        <section className="sb-surface" data-testid="page-surface">
          <h2>The page</h2>
          <Conversation
            surface="page"
            messages={messages}
            loading={loading}
            error={error}
            notice={notice}
            fallbackUsed={fallbackUsed}
            prototypeNote={prototypeNote}
            prototypeBadge={prototypeBadge}
            prototypeBadgeLabel={prototypeBadgeLabel}
          />
          <Composer surface="page" topic={topic} ask={ask} />
        </section>

        <section className="sb-surface sb-surface-floating" data-testid="panel-surface">
          <h2>The floating panel</h2>
          {!panelOpen ? (
            <button
              type="button"
              data-testid="floating-open"
              onClick={() => setPanelOpen(true)}
            >
              Open the assistant
            </button>
          ) : (
            <>
              <Conversation
                surface="panel"
                messages={messages}
                loading={loading}
                error={error}
                notice={notice}
                fallbackUsed={fallbackUsed}
                prototypeNote={prototypeNote}
                prototypeBadge={prototypeBadge}
                prototypeBadgeLabel={prototypeBadgeLabel}
              />
              <Composer surface="panel" topic={topic} ask={ask} />
              <button type="button" data-testid="floating-close" onClick={() => setPanelOpen(false)}>
                Close
              </button>
            </>
          )}
        </section>
      </div>
    </div>
  );
}

/**
 * THE LABEL OF A LINE — the three kinds of answer, told apart.
 *
 * A model answer, a scripted fallback and a refusal are three different
 * things, and a person must never read one as another. The refusal used to
 * be drawn with the label of a model answer: the server had said "no", and
 * the screen said "Model answer".
 *
 * @param {object} message the line of the conversation
 * @returns {string} the label of the line
 */
function labelOf(message) {
  switch (message.kind) {
    case MESSAGE_KIND.REFUSAL:
      return "No answer";
    case MESSAGE_KIND.FALLBACK:
      return "Scripted answer";
    case MESSAGE_KIND.MODEL:
      return "Model answer";
    default:
      /* A line of an older shape: the flags decide. */
      if (message.failed) return "No answer";
      if (message.fallback) return "Scripted answer";
      return "Model answer";
  }
}

/**
 * A conversation, drawn.
 *
 * Both surfaces draw it with the SAME components and the SAME store, which
 * is why they cannot disagree about the answer.
 */
function Conversation({
  surface,
  messages,
  loading,
  error,
  notice,
  fallbackUsed,
  prototypeNote,
  prototypeBadge,
  prototypeBadgeLabel,
}) {
  return (
    <div className="sb-conversation">
      <div className="sb-labels">
        <span className="sb-badge" data-testid={`${surface}-badge`} title={prototypeNote}>
          {prototypeBadge}
        </span>
        <span className="sb-badge-label" data-testid={`${surface}-badge-label`}>
          {prototypeBadgeLabel}
        </span>
      </div>

      <p className="sb-note" data-testid={`${surface}-note`}>
        {prototypeNote}
      </p>

      <div className="sb-messages">
        {messages.length === 0 ? (
          <p className="sb-muted">No question yet.</p>
        ) : (
          messages.map((message) => (
            <div
              key={message.id}
              data-testid={`${surface}-${message.from === "ai" ? "answer" : "question"}`}
              data-from={message.from}
              data-text={message.text}
              data-from-server={String(Boolean(message.fromServer))}
              data-fallback={String(Boolean(message.fallback))}
              data-failed={String(Boolean(message.failed))}
              data-answer-kind={message.kind || (message.from === "me" ? "question" : "model")}
            >
              <ChatMessageStub
                mine={message.from === "me"}
                text={message.text}
                at={message.at}
                tone="ai"
                state={message.failed ? "failed" : "normal"}
                avatar={<span className="sb-face">{message.from === "me" ? "You" : "AI"}</span>}
                hasAvatar
                actions={
                  message.from === "ai" ? (
                    <span
                      className="sb-answer-label"
                      data-testid={`${surface}-answer-label`}
                      data-answer-kind={message.kind || "model"}
                    >
                      {labelOf(message)}
                    </span>
                  ) : null
                }
              />
            </div>
          ))
        )}
      </div>

      {loading ? <p className="sb-muted">Thinking…</p> : null}
      {notice ? (
        <p className="sb-notice" data-testid={`${surface}-notice`}>
          {notice}
        </p>
      ) : null}
      {error ? (
        <p className="sb-error" data-testid={`${surface}-error`}>
          {error.code}: {error.message}
        </p>
      ) : null}
      {fallbackUsed ? (
        <p className="sb-muted" data-testid={`${surface}-fallback`}>
          The last answer came from the scripted corpus.
        </p>
      ) : null}
    </div>
  );
}

/** A composer. One per surface; both of them ask the same store. */
function Composer({ surface, topic, ask }) {
  const [draft, setDraft] = useState("");

  const send = async (event) => {
    event.preventDefault();
    const value = draft.trim();
    if (!value) return;
    setDraft("");
    await ask(value, { topic, surface });
  };

  return (
    <form className="sb-composer" onSubmit={send}>
      <input
        data-testid={`${surface}-input`}
        value={draft}
        onChange={(event) => setDraft(event.target.value)}
        placeholder="Ask a question"
        aria-label={`Ask a question (${surface})`}
      />
      <button type="submit" data-testid={`${surface}-send`}>
        Send
      </button>
    </form>
  );
}
