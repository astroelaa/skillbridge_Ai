/**
 * SkillBridge — where the access token lives.
 *
 * THE STORAGE STRATEGY, AND WHY
 *
 * The access token is kept in `sessionStorage`, and nowhere else.
 *
 *   • It SURVIVES A RELOAD — the session of the app survives a refresh, and
 *     the token has to survive it too, or every refresh would sign the
 *     person out.
 *   • It DIES WITH THE TAB — the browser throws the session storage away
 *     when the tab is closed. The sign-in of this application has always
 *     belonged to the browsing session and not to the machine: the marker of
 *     the sign-in already lives in the session storage, next to this token.
 *   • It IS NOT IN THE PERSISTED STATE — the store writes its state to
 *     `localStorage`, which is shared by every tab of the browser and
 *     survives the browser itself. The token is not part of that write, so
 *     it does not outlive the tab.
 *
 * WHAT THIS IS NOT
 *
 * Browser storage is not a secure place for a secret. Any script that runs
 * on this origin can read the token — a cross-site scripting defect would
 * hand it over — and the browser's own extensions can read it too. The
 * storage only decides how LONG a token lives and how WIDE it is shared; it
 * does not make the token secret.
 *
 * The smaller the window, the smaller the exposure. An `HttpOnly` cookie
 * would be better, but this application has no server-side session and the
 * backend contract hands the token to the browser in the body of its answer,
 * so a cookie cannot be used without a change to the backend that this phase
 * does not make.
 *
 * WHAT IS NEVER STORED
 *
 * The password is never stored here, and never stored anywhere: it travels
 * in one request body and is gone when the answer arrives. The
 * email-verification token is never stored either — it is used once and
 * forgotten.
 */

/** The key of the token inside the session storage. */
export const ACCESS_TOKEN_KEY = "skillbridge-access-token";

/**
 * The token of this browsing session, or null.
 *
 * A browser without a session storage (a private mode that refuses it, a
 * disabled store) simply has no token: the person is a guest, and the app
 * says so.
 */
export function readAccessToken() {
  try {
    const store = globalThis.sessionStorage;
    if (!store) return null;
    return store.getItem(ACCESS_TOKEN_KEY) || null;
  } catch {
    return null;
  }
}

/** Records the token of this browsing session. */
export function writeAccessToken(token) {
  try {
    const store = globalThis.sessionStorage;
    if (!store) return;
    if (token) store.setItem(ACCESS_TOKEN_KEY, token);
    else store.removeItem(ACCESS_TOKEN_KEY);
  } catch {
    /* A browser without a session storage simply has no token. */
  }
}

/** Forgets the token — the sign-in is over, or it never was. */
export function clearAccessToken() {
  writeAccessToken(null);
}

/**
 * Whether this browser holds a token.
 *
 * It is a question about the STORAGE, not about the account: a token can be
 * there and be expired, and the backend is the only one who can say.
 */
export function hasAccessToken() {
  return Boolean(readAccessToken());
}

export default {
  ACCESS_TOKEN_KEY,
  readAccessToken,
  writeAccessToken,
  clearAccessToken,
  hasAccessToken,
};
