/**
 * SkillBridge — the one door to the HTTP API.
 *
 * WHY THIS FILE EXISTS
 *
 * Every call to the backend goes through here: the base URL is resolved in
 * one place, the JSON is read in one place, a failure is turned into one
 * kind of error in one place, and the timeout is the same for every call.
 * A screen never builds a URL and never sees a raw response.
 *
 * WHAT IT DELIBERATELY DOES NOT DO
 *
 * It never logs anything. Not the request, not the body, not the answer, not
 * the error: a request to this API can carry a password, an access token or
 * an email-verification token, and a log line is the one place where those
 * would outlive the request that carried them. The failure a caller receives
 * carries the status and the code of the backend — never the body of the
 * request that failed.
 *
 * The failure of the backend arrives in ONE envelope:
 *
 *   { "error": { "code": "SB064", "message": "...", "status": 401,
 *                "path": "/api/auth/login", "timestamp": "...", "details": {} } }
 *
 * The message inside it is the sentence the backend wrote, and it is safe to
 * show: it never carries a token, a password or a statement. A failure that
 * is NOT that envelope — a proxy, a gateway, a page of HTML — becomes a
 * generic message, because an unknown body is not something to show to a
 * person.
 *
 * THE ONE RETRY
 *
 * A call that comes back 401 with a bearer token may be tried once more, with
 * a token that is still good. The client itself does not know how a fresh
 * token is obtained — it asks the handler it was built with, and it asks it
 * once. A call that is refused again is a failure, and it is reported as one.
 */

/** How long a call may take before it is given up on. */
export const DEFAULT_TIMEOUT_MS = 15000;

/** The failure of a call. Everything the caller needs, and nothing more. */
export class ApiError extends Error {
  constructor(message, { status = 0, code = "REQUEST_FAILED", details = {}, path = "" } = {}) {
    super(message);
    this.name = "ApiError";
    /** The HTTP status, or 0 when the server was never reached. */
    this.status = status;
    /** The machine-readable code: the SQLSTATE of the backend, or a code of this layer. */
    this.code = code;
    /** The extra fields of a validation failure. */
    this.details = details || {};
    /** The path that was asked for. */
    this.path = path;
  }

  /** True when the server was never reached — the network, not the answer. */
  get isNetworkError() {
    return this.status === 0;
  }
}

/**
 * Builds a client.
 *
 * @param {object} options
 * @param {string} options.baseUrl        the root of the API, e.g. "/api"
 * @param {Function} options.fetchImpl    the fetch to use; the browser's by default
 * @param {number} options.timeoutMs      how long a call may take
 * @param {Function} options.onUnauthorized  what to do when a call comes back 401
 *   with a bearer token: it is given the call and returns the token the call
 *   should be tried again with — or null, when there is nothing to try again
 *   with. It is called ONCE per call, so a refused call can never become a
 *   loop.
 */
export function createHttpClient({
  baseUrl = "",
  fetchImpl,
  timeoutMs = DEFAULT_TIMEOUT_MS,
  onUnauthorized,
} = {}) {
  const root = String(baseUrl ?? "").replace(/\/+$/, "");
  const doFetch =
    fetchImpl || ((...args) => globalThis.fetch(...args));

  /**
   * Makes one call.
   *
   * @param {string} path   the path under the base URL, e.g. "/auth/login"
   * @param {object} options
   * @param {string} options.method
   * @param {object} options.body      the JSON body, if any
   * @param {string} options.token     the bearer token, if the call carries one
   * @param {number} options.timeout
   * @param {boolean} options.retried  whether this call is already the retry
   * @returns {Promise<object|null>} the parsed answer, or null for an empty one
   */
  async function request(
    path,
    { method = "GET", body, token, timeout = timeoutMs, retried = false } = {},
  ) {
    const url = `${root}${path.startsWith("/") ? path : `/${path}`}`;
    const controller = typeof AbortController === "function" ? new AbortController() : null;
    const timer =
      controller && timeout > 0 ? setTimeout(() => controller.abort(), timeout) : null;

    let response;
    try {
      const headers = { Accept: "application/json" };
      if (body !== undefined) headers["Content-Type"] = "application/json";
      if (token) headers.Authorization = `Bearer ${token}`;
      response = await doFetch(url, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: controller?.signal,
      });
    } catch (error) {
      /* The server was never reached, or the call was given up on. */
      const aborted = error?.name === "AbortError";
      throw new ApiError(
        aborted
          ? "The server took too long to answer. Please try again."
          : "We could not reach the server. Check your connection and try again.",
        {
          status: 0,
          code: aborted ? "TIMEOUT" : "NETWORK_ERROR",
          path,
        },
      );
    } finally {
      if (timer) clearTimeout(timer);
    }

    const payload = await readJson(response);

    if (!response.ok) {
      const envelope = payload?.error;

      /*
       * ONE RENEWAL, ONE RETRY.
       *
       * A call that comes back 401 with a bearer token is tried once more
       * with a token that is still good. The retry is the last one: a call
       * that is refused again is a failure, and it is reported as one — there
       * is no loop here and no second renewal.
       *
       * A 401 that carries NO token is not touched: the refusal of a wrong
       * password is a 401 as well, and a renewal must never stand in for a
       * credential that is wrong.
       */
      if (response.status === 401 && token && !retried && typeof onUnauthorized === "function") {
        const fresh = await askForAFreshToken({ path, token, code: envelope?.code || null });
        if (fresh) {
          return await request(path, { method, body, token: fresh, timeout, retried: true });
        }
      }

      throw new ApiError(
        envelope?.message || "The request could not be completed.",
        {
          status: response.status,
          code: envelope?.code || `HTTP_${response.status}`,
          details: envelope?.details || {},
          path,
        },
      );
    }

    return payload;
  }

  /**
   * Asks for a token to try the call again with.
   *
   * A handler that fails is a handler that has no token to give: the refusal
   * of the call is then reported as it came, and the answer of the server is
   * not replaced by an error of this layer.
   */
  async function askForAFreshToken(context) {
    try {
      return await onUnauthorized(context);
    } catch {
      return null;
    }
  }

  return {
    request,
    get: (path, options) => request(path, { ...options, method: "GET" }),
    post: (path, body, options) => request(path, { ...options, method: "POST", body }),
    delete: (path, options) => request(path, { ...options, method: "DELETE" }),
  };
}

/**
 * Reads the body of a response as JSON, or as nothing.
 *
 * A body that is not JSON is not an error: it becomes null, and the caller
 * sees an empty answer rather than a crash.
 */
async function readJson(response) {
  let text = "";
  try {
    text = await response.text();
  } catch {
    return null;
  }
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

export default { createHttpClient, ApiError, DEFAULT_TIMEOUT_MS };
