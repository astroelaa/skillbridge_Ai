const API = "/api/v1";
const chatList = document.querySelector("#chat-list");
const chatCount = document.querySelector("#chat-count");
const chatTitle = document.querySelector("#chat-title");
const messagesView = document.querySelector("#messages");
const welcome = document.querySelector("#welcome");
const composer = document.querySelector("#composer");
const questionInput = document.querySelector("#question");
const sendButton = document.querySelector("#send-button");
const newChatButton = document.querySelector("#new-chat");

const chats = new Map();
const busyChats = new Set();
let activeChatId = null;

function formatTime(value) {
  return new Intl.DateTimeFormat("ar-EG", { hour: "2-digit", minute: "2-digit" }).format(
    new Date(value),
  );
}

async function request(path, options = {}) {
  const response = await fetch(`${API}${path}`, {
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    ...options,
  });
  if (!response.ok) {
    const detail = await response.json().catch(() => ({}));
    throw new Error(detail.detail || `HTTP ${response.status}`);
  }
  return response.status === 204 ? null : response.json();
}

function renderChatList() {
  const ordered = [...chats.values()].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt));
  chatCount.textContent = String(ordered.length);
  chatList.replaceChildren();
  if (!ordered.length) {
    const empty = document.createElement("p");
    empty.className = "empty-history";
    empty.textContent = "لسه مفيش محادثات";
    chatList.append(empty);
    return;
  }
  for (const chat of ordered) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = `chat-item${chat.id === activeChatId ? " active" : ""}`;
    button.setAttribute("aria-current", chat.id === activeChatId ? "page" : "false");
    const symbol = document.createElement("span");
    symbol.className = "chat-symbol";
    symbol.textContent = "◌";
    const name = document.createElement("span");
    name.className = "chat-name";
    name.textContent = chat.title || "محادثة جديدة";
    button.append(symbol, name);
    button.addEventListener("click", () => openChat(chat.id));
    chatList.append(button);
  }
}

function renderMessages(chat) {
  messagesView.replaceChildren();
  chatTitle.textContent = chat.title || "محادثة جديدة";
  if (!chat.messages?.length) {
    messagesView.append(welcome);
    return;
  }
  for (const message of chat.messages) {
    messagesView.append(createMessageNode(message));
  }
  messagesView.scrollTop = messagesView.scrollHeight;
}

function createMessageNode(message) {
  const article = document.createElement("article");
  article.className = `message ${message.role}`;
  article.dataset.messageId = message.id;
  const label = document.createElement("p");
  label.className = "message-label";
  label.textContent = message.role === "user" ? `أنت · ${formatTime(message.createdAt)}` : "Agent v2";
  const body = document.createElement("div");
  body.className = "message-body";
  if (message.status === "error") body.classList.add("message-error");
  body.textContent = message.content || (message.status === "streaming" ? "بيفكر…" : "");
  article.append(label, body);
  if (message.role === "assistant") {
    const steps = document.createElement("details");
    steps.className = "agent-steps";
    steps.open = true;
    steps.hidden = !message.steps?.length && message.status !== "streaming";
    const summary = document.createElement("summary");
    summary.textContent = "خطوات الـAgent";
    const list = document.createElement("div");
    list.className = "agent-step-list";
    steps.append(summary, list);
    article.append(steps);
    for (const step of message.steps || []) renderAgentStep(list, step);
  }
  return article;
}

function formatStepValue(value) {
  if (typeof value === "string") return value;
  if (value === undefined) return "";
  return JSON.stringify(value, null, 2);
}

function statusLabel(status) {
  if (status === "running") return "جاري التنفيذ";
  if (status === "complete") return "اكتملت";
  if (status === "error") return "فشلت";
  return "";
}

function renderAgentStep(list, step) {
  if (step.type === "system_prompt") {
    const card = document.createElement("section");
    card.className = "agent-step system-prompt-step";
    const title = document.createElement("strong");
    title.textContent = "System Prompt";
    const prompt = document.createElement("pre");
    prompt.textContent = step.prompt || "";
    card.append(title, prompt);
    list.append(card);
    return;
  }

  if (step.type === "model_start") {
    const card = document.createElement("p");
    card.className = "agent-step model-step";
    card.textContent = "تشغيل الـAgent · " + (statusLabel(step.status) || "بدأ");
    list.append(card);
    return;
  }

  if (step.type !== "tool_start") return;
  const details = document.createElement("details");
  details.className = "agent-step tool-step";
  details.open = true;
  details.dataset.callId = step.call_id || "";
  const summary = document.createElement("summary");
  const name = document.createElement("strong");
  name.textContent = step.tool_name || "أداة";
  const status = document.createElement("span");
  status.className = "tool-status " + (step.status || "running");
  status.textContent = statusLabel(step.status || "running");
  summary.append(name, status);

  const content = document.createElement("div");
  content.className = "tool-step-content";
  const inputTitle = document.createElement("span");
  inputTitle.textContent = "المدخلات";
  const input = document.createElement("pre");
  input.textContent = formatStepValue(step.input);
  content.append(inputTitle, input);

  if (step.output !== undefined || step.outputPreview) {
    const outputTitle = document.createElement("span");
    outputTitle.textContent = "النتيجة";
    const output = document.createElement("pre");
    output.textContent = step.output !== undefined
      ? formatStepValue(step.output)
      : step.outputPreview;
    content.append(outputTitle, output);
  }
  if (step.error) {
    const error = document.createElement("p");
    error.className = "tool-error";
    error.textContent = step.error;
    content.append(error);
  }
  details.append(summary, content);
  list.append(details);
}

function recordAgentStep(chat, message, event) {
  message.steps ||= [];
  if (event.type === "tool_start") {
    message.steps.push(event);
  } else if (event.type === "system_prompt" || event.type === "model_start") {
    const existing = message.steps.findIndex((step) => step.id === event.id);
    if (existing >= 0) message.steps[existing] = { ...message.steps[existing], ...event };
    else message.steps.push(event);
  } else if (event.type === "tool_output_delta") {
    const step = [...message.steps].reverse().find(
      (item) => item.type === "tool_start" && item.call_id === event.call_id,
    );
    if (step) step.outputPreview = (step.outputPreview || "") + (event.delta || "");
  } else if (event.type === "tool_end") {
    const step = [...message.steps].reverse().find(
      (item) => item.type === "tool_start" && item.call_id === event.call_id,
    );
    if (step) Object.assign(step, event, { status: event.error ? "error" : "complete" });
  }

  if (chat.id !== activeChatId) return;
  const article = messagesView.querySelector("[data-message-id=\"" + CSS.escape(message.id) + "\"]");
  const details = article?.querySelector(".agent-steps");
  if (details) details.hidden = false;
  const list = article?.querySelector(".agent-step-list");
  if (!list) return;
  list.replaceChildren();
  for (const step of message.steps) renderAgentStep(list, step);
  messagesView.scrollTop = messagesView.scrollHeight;
}

function appendMessage(chat, message) {
  chat.messages.push(message);
  if (chat.id === activeChatId) {
    if (welcome.isConnected) welcome.remove();
    messagesView.append(createMessageNode(message));
    messagesView.scrollTop = messagesView.scrollHeight;
  }
}

function updateAssistantMessage(chat, message, delta = "") {
  message.content += delta;
  if (chat.id !== activeChatId) return;
  const body = messagesView.querySelector(`[data-message-id="${CSS.escape(message.id)}"] .message-body`);
  if (body) {
    body.textContent = message.content || "بيفكر…";
    messagesView.scrollTop = messagesView.scrollHeight;
  }
}

async function openChat(chatId) {
  activeChatId = chatId;
  renderChatList();
  try {
    const chat = await request(`/chats/${encodeURIComponent(chatId)}`);
    chats.set(chat.id, chat);
    renderMessages(chat);
  } catch (error) {
    showError(error.message);
  }
}

async function createChat() {
  try {
    const chat = await request("/chats", { method: "POST", body: "{}" });
    chats.set(chat.id, chat);
    activeChatId = chat.id;
    renderChatList();
    renderMessages(chat);
    questionInput.focus();
  } catch (error) {
    showError(error.message);
  }
}

function showError(message) {
  const error = document.createElement("p");
  error.className = "message-label message-error";
  error.textContent = message;
  messagesView.append(error);
}

function parseSseBlock(block) {
  const lines = block.split(/\r?\n/);
  const eventName = lines.find((line) => line.startsWith("event:"))?.slice(6).trim() || "message";
  const data = lines.filter((line) => line.startsWith("data:")).map((line) => line.slice(5).trim()).join("\n");
  if (!data) return null;
  try {
    return { eventName, data: JSON.parse(data) };
  } catch {
    return { eventName, data: { message: data } };
  }
}

async function consumeStream(response, chat, assistantMessage) {
  if (!response.body) throw new Error("المتصفح لم يستقبل stream من الخادم.");
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let terminalError = null;

  while (true) {
    const { value, done } = await reader.read();
    buffer += decoder.decode(value || new Uint8Array(), { stream: !done });
    let boundary;
    while ((boundary = buffer.indexOf("\n\n")) >= 0) {
      const block = buffer.slice(0, boundary);
      buffer = buffer.slice(boundary + 2);
      const frame = parseSseBlock(block);
      if (!frame) continue;
      if (frame.eventName === "text_delta") {
        updateAssistantMessage(chat, assistantMessage, frame.data.text || "");
      } else if (frame.eventName === "agent_event") {
        window.dispatchEvent(new CustomEvent("agent-v2-event", { detail: frame.data }));
      } else if (frame.eventName === "agent_step") {
        recordAgentStep(chat, assistantMessage, frame.data);
      } else if (frame.eventName === "error") {
        terminalError = frame.data.message || "حصل خطأ أثناء الرد.";
      } else if (frame.eventName === "done") {
        assistantMessage.status = "complete";
      }
    }
    if (done) break;
  }
  if (terminalError) throw new Error(terminalError);
}

async function sendQuestion(question) {
  if (!activeChatId) await createChat();
  const chat = chats.get(activeChatId);
  if (!chat || busyChats.has(chat.id)) return;

  const chatId = chat.id;
  const now = new Date().toISOString();
  const userMessage = { id: crypto.randomUUID(), role: "user", content: question, createdAt: now };
  const assistantMessage = { id: crypto.randomUUID(), role: "assistant", content: "", createdAt: now, status: "streaming" };
  appendMessage(chat, userMessage);
  appendMessage(chat, assistantMessage);
  if (chat.title === "محادثة جديدة") chat.title = question.slice(0, 48) + (question.length > 48 ? "…" : "");
  chat.updatedAt = now;
  renderChatList();
  busyChats.add(chatId);
  sendButton.disabled = true;

  try {
    const response = await fetch(`${API}/chats/${encodeURIComponent(chatId)}/messages/stream`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "text/event-stream" },
      body: JSON.stringify({ question }),
    });
    if (!response.ok) {
      const detail = await response.json().catch(() => ({}));
      throw new Error(detail.detail || `HTTP ${response.status}`);
    }
    await consumeStream(response, chat, assistantMessage);
    chat.updatedAt = new Date().toISOString();
  } catch (error) {
    assistantMessage.status = "error";
    if (!assistantMessage.content) assistantMessage.content = error.message;
    else assistantMessage.content += `\n\n${error.message}`;
    if (chat.id === activeChatId) renderMessages(chat);
  } finally {
    busyChats.delete(chatId);
    sendButton.disabled = false;
    renderChatList();
  }
}

composer.addEventListener("submit", async (event) => {
  event.preventDefault();
  const question = questionInput.value.trim();
  if (!question) return;
  questionInput.value = "";
  questionInput.style.height = "auto";
  await sendQuestion(question);
});

questionInput.addEventListener("keydown", (event) => {
  if (event.key === "Enter" && !event.shiftKey) {
    event.preventDefault();
    composer.requestSubmit();
  }
});

questionInput.addEventListener("input", () => {
  questionInput.style.height = "auto";
  questionInput.style.height = `${Math.min(questionInput.scrollHeight, 180)}px`;
});

newChatButton.addEventListener("click", createChat);

async function boot() {
  try {
    const saved = await request("/chats");
    for (const chat of saved) chats.set(chat.id, chat);
    renderChatList();
    if (saved.length) await openChat(saved[0].id);
    else await createChat();
  } catch (error) {
    showError(`تعذر الاتصال بخادم agent_v2: ${error.message}`);
  }
}

boot();
