/**
 * SkillBridge AI — the conversation state.
 *
 * WHAT THIS STORE IS
 *
 * The conversation, and nothing else. It holds:
 *
 *   • the messages of the conversation;
 *   • whether an answer is on its way;
 *   • the error, when the assistant refused;
 *   • the notice, when the answer was a fallback or the quota is spent;
 *   • whether the last answer came from the fallback;
 *   • the prototype labels.
 *
 * WHAT IT DELIBERATELY DOES NOT HOLD
 *
 * No session. No request. No payment. No notification. No wallet. The
 * assistant READS the caller's categories through the server and it creates
 * nothing: there is no row to hold, because there is no row. A conversation
 * lives in this store and in the component state of the surface that shows
 * it, and it dies with the tab.
 *
 * WHY IT IS A SEPARATE STORE
 *
 * The prototype kept the conversation in the component and the scripted
 * answers in a second service module, and the two surfaces drifted apart.
 * One store, one matcher and one client are what make the two surfaces
 * agree.
 */

import { create } from "zustand";

import { aiApi } from "../services/aiApi.js";
import {
  PROTOTYPE_BADGE,
  PROTOTYPE_BADGE_LABEL,
  PROTOTYPE_NOTE,
  SAMPLE_PROMPTS,
} from "../services/aiFallback.js";

/**
 * THE FOUR KINDS OF A LINE.
 *
 * A line of the conversation is one of exactly four things, and a surface
 * that draws a line MUST be able to tell them apart:
 *
 *   • QUESTION — what the person asked;
 *   • MODEL    — the answer of the model, reached through the server;
 *   • FALLBACK — the scripted answer of the browser, labelled as such;
 *   • REFUSAL  — the assistant did not answer: AI001, AI002, AI003, a
 *                provider that failed, a server that could not answer.
 *
 * A refusal is NOT an answer. It used to be drawn with the label of a model
 * answer, and a person could not tell a sentence the model wrote from a
 * sentence the server refused to give. The kind is on the line itself, so
 * every surface draws the four kinds the same way.
 */
export const MESSAGE_KIND = {
  QUESTION: "question",
  MODEL: "model",
  FALLBACK: "fallback",
  REFUSAL: "refusal",
};

/**
 * The client this store talks to.
 *
 * It is a module-level variable and NOT a part of the store's state: a
 * service is not state, and the store must not grow a place where a core
 * record could hide.
 */
let client = aiApi;

/** Hands the store a different client. The tests use it; the app does not. */
export function configureAiApi(next) {
  client = next || aiApi;
}

/** The client the store talks to. */
export function currentAiApi() {
  return client;
}

/** The time shown beside a message. */
function stamp() {
  try {
    return new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  } catch {
    return "";
  }
}

/** A message id that is unique inside one conversation. */
let sequence = 0;
function nextId() {
  sequence += 1;
  return `ai-${sequence}`;
}

export const useAiStore = create((set, get) => ({
  /** The conversation. It lives here and nowhere else. */
  messages: [],

  /** True while an answer is on its way. */
  loading: false,

  /** The last refusal, or null. */
  error: null,

  /** The last notice — a quota notice, a fallback notice — or null. */
  notice: null,

  /** True when the last answer came from the scripted fallback. */
  fallbackUsed: false,

  /** The topic of the last answer, or null. */
  topic: null,

  /* The prototype labels. They are shown while the assistant is scripted. */
  prototypeNote: PROTOTYPE_NOTE,
  prototypeBadge: PROTOTYPE_BADGE,
  prototypeBadgeLabel: PROTOTYPE_BADGE_LABEL,
  samplePrompts: SAMPLE_PROMPTS,

  /**
   * Asks the assistant a question and puts the answer in the conversation.
   *
   * The question is shown first, so the person sees what they asked, and the
   * answer follows. A refusal is shown as a failed line: it never looks like
   * an answer that arrived.
   *
   * @param {string} question  what was asked
   * @param {object} [options]
   * @param {string} [options.topic]    the topic the person is in
   * @param {object} [options.context]  the categories to ask the server for
   * @param {string} [options.surface]  which surface asked ("page" | "panel")
   * @param {object} [options.api]      a client to use instead of the default
   * @returns {Promise<object|null>} the result, or null when it failed
   */
  ask: async (question, options = {}) => {
    const asked = typeof question === "string" ? question.trim() : "";
    const topic = typeof options.topic === "string" ? options.topic : null;
    const surface = typeof options.surface === "string" ? options.surface : "page";
    const api = options.api || client;

    if (!asked) {
      set({
        error: { code: "AI001", message: "Type a question before you send it." },
        notice: null,
        loading: false,
      });
      return null;
    }

    const at = stamp();
    const mine = {
      id: nextId(),
      from: "me",
      text: asked,
      at,
      kind: MESSAGE_KIND.QUESTION,
      failed: false,
      fallback: false,
      model: null,
      requestId: null,
      fromServer: false,
      surface,
    };

    set((state) => ({
      messages: [...state.messages, mine],
      loading: true,
      error: null,
      notice: null,
    }));

    let result = null;
    try {
      result = await api.ask({
        question: asked,
        topic,
        context: options.context || null,
      });
    } catch (error) {
      const failure = {
        code: error?.code || "REQUEST_FAILED",
        message: error?.message || "The assistant could not answer.",
      };
      set((state) => ({
        loading: false,
        error: failure,
        messages: [
          ...state.messages,
          {
            id: nextId(),
            from: "ai",
            text: failure.message,
            at: stamp(),
            kind: MESSAGE_KIND.REFUSAL,
            failed: true,
            fallback: false,
            model: null,
            requestId: null,
            fromServer: false,
            surface,
          },
        ],
      }));
      return null;
    }

    if (!result) {
      set({ loading: false });
      return null;
    }

    /* A refusal: the line is shown as failed, and it is not an answer. */
    if (result.error) {
      set((state) => ({
        loading: false,
        error: { code: result.error.code, message: result.error.message },
        notice: result.notice || null,
        fallbackUsed: false,
        topic: result.topic ?? topic,
        messages: [
          ...state.messages,
          {
            id: nextId(),
            from: "ai",
            text: result.error.message,
            at: stamp(),
            kind: MESSAGE_KIND.REFUSAL,
            failed: true,
            fallback: false,
            model: null,
            requestId: result.requestId || null,
            fromServer: false,
            surface,
          },
        ],
      }));
      return result;
    }

    /*
     * The answer.
     *
     * A fallback answer carries its label with it: `fallback` is true, `kind`
     * is "fallback" and `model` is null, so the surface can never present a
     * scripted sentence as a model answer. The answer of the model carries
     * `kind` "model" and the identifier of the model that wrote it.
     */
    set((state) => ({
      loading: false,
      error: null,
      notice: result.notice || null,
      fallbackUsed: result.fallbackUsed === true,
      topic: result.topic ?? topic,
      messages: [
        ...state.messages,
        {
          id: nextId(),
          from: "ai",
          text: result.answer,
          at: stamp(),
          kind: result.fallbackUsed === true ? MESSAGE_KIND.FALLBACK : MESSAGE_KIND.MODEL,
          failed: false,
          fallback: result.fallbackUsed === true,
          model: result.model || null,
          requestId: result.requestId || null,
          fromServer: result.fromServer === true,
          sources: Array.isArray(result.sources) ? result.sources : [],
          surface,
        },
      ],
    }));

    return result;
  },

  /** Empties the conversation. */
  reset: () =>
    set({
      messages: [],
      loading: false,
      error: null,
      notice: null,
      fallbackUsed: false,
      topic: null,
    }),

  /** Takes the error away. */
  clearError: () => set({ error: null }),

  /** The last answer of the conversation, or null. */
  lastAnswer: () => {
    const { messages } = get();
    for (let index = messages.length - 1; index >= 0; index -= 1) {
      if (messages[index].from === "ai") return messages[index];
    }
    return null;
  },
}));

export default useAiStore;
