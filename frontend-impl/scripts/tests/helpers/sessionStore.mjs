/**
 * A session storage for the tests.
 *
 * The vendored `authSession.js` keeps the access token in `sessionStorage`,
 * and Node has none. This is a minimal stand-in with the same four methods,
 * so the tests exercise the REAL token path — the same `writeAccessToken`,
 * the same `readAccessToken`, the same `clearAccessToken`.
 */

export function installSessionStorage(initial = {}) {
  const store = new Map(Object.entries(initial));
  globalThis.sessionStorage = {
    getItem(key) {
      return store.has(key) ? store.get(key) : null;
    },
    setItem(key, value) {
      store.set(key, String(value));
    },
    removeItem(key) {
      store.delete(key);
    },
    clear() {
      store.clear();
    },
    get length() {
      return store.size;
    },
  };
  return store;
}

export function uninstallSessionStorage() {
  delete globalThis.sessionStorage;
}
