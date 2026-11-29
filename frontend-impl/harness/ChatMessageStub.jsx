import { clsx } from "clsx";

/**
 * ChatMessageStub — the harness's copy of the shared bubble.
 *
 * WHY IT EXISTS
 *
 * The production `ChatMessage` is a CORE module and this sandbox does not
 * touch it. The harness needs a bubble to draw the conversation with, so it
 * has one — and it has one with EXACTLY the same props, so that the swap at
 * integration is one import line:
 *
 *   import { ChatMessage } from "../../components/ui/ChatMessage";
 *
 * and nothing else changes.
 *
 * The props are therefore the production contract, unchanged:
 *
 *   mine, text, at, tone, state, avatar, hasAvatar, maxWidthClass,
 *   bubbleClassName, className, children, actions
 *
 * `tone` is "light" | "dark" | "ai" and `state` is "normal" | "failed" —
 * the same two axes the production component has. A failed answer is drawn
 * in the colour of a problem, so it can never look like an answer that
 * arrived.
 */

export function ChatMessageStub({
  mine = false,
  text = "",
  at = "",
  tone = "light",
  state = "normal",
  avatar = null,
  hasAvatar = null,
  className = "",
  children = null,
  actions = null,
  maxWidthClass = "max-w-[78%]",
  bubbleClassName = "",
}) {
  const failed = state === "failed";
  const showSlot = hasAvatar === null ? Boolean(avatar) : hasAvatar;

  const slot = showSlot ? (
    <div className="sb-avatar-slot" data-chat-avatar={mine ? "mine" : "theirs"}>
      {avatar}
    </div>
  ) : null;

  return (
    <div
      data-chat-row={mine ? "mine" : "theirs"}
      className={clsx(
        "sb-row",
        mine ? "sb-row-mine" : "sb-row-theirs",
        actions && "sb-row-with-actions",
        className,
      )}
    >
      {!mine && slot}

      <div className={clsx("sb-column", maxWidthClass)}>
        <div
          data-chat-bubble={mine ? "mine" : "theirs"}
          className={clsx("sb-bubble", `sb-tone-${tone}`, bubbleClassName)}
          data-state={failed ? "failed" : "normal"}
        >
          {children ?? <p className="sb-text">{text}</p>}
          {at ? <p className="sb-at">{at}</p> : null}
        </div>

        {actions ? <div className="sb-actions">{actions}</div> : null}
      </div>

      {mine && slot}
    </div>
  );
}

export default ChatMessageStub;
