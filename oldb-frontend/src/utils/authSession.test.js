import { clearAuth, persistAuth, renewSession, hydrateAuth } from "./authSession";

const jwt = exp => "test." + btoa(JSON.stringify({ exp })) + ".signature";
const fresh = jwt(Date.now() / 1000 + 900);
const expired = { token: jwt(1), refreshToken: "previous" };

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
  global.fetch = jest.fn().mockResolvedValue({
    ok: true,
    json: async () => ({ token: fresh, refreshToken: "rotated" }),
  });
  AbortSignal.timeout = jest.fn();
});

test("remembered login rotates once on reopening the browser", async () => {
  persistAuth(expired, true);
  sessionStorage.clear();
  await Promise.all([renewSession(), renewSession()]);
  expect(fetch).toHaveBeenCalledTimes(1);
  expect(hydrateAuth()).toBe(fresh);
  expect(localStorage.getItem("refreshToken")).toBe("rotated");
});

test("temporary sessions do not persist across browser sessions", async () => {
  persistAuth(expired, false);
  await renewSession();
  expect(hydrateAuth()).toBe(fresh);
  sessionStorage.clear();
  expect(hydrateAuth()).toBeNull();
  expect(localStorage.getItem("refreshToken")).toBeNull();
});

test("sign out during refresh cannot restore the old account", async () => {
  persistAuth(expired);
  const pending = renewSession();
  clearAuth();
  await pending;
  expect(hydrateAuth()).toBeNull();
});

test("rejected refresh clears credentials", async () => {
  persistAuth(expired);
  fetch.mockResolvedValueOnce({ status: 401 });
  await renewSession();
  expect(localStorage.getItem("refreshToken")).toBeNull();
  expect(sessionStorage.getItem("token")).toBeNull();
});
