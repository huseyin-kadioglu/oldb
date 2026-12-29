import { useEffect, useState } from "react";
import { getAdminDashboard, isAdminRole, loginAccount, logout } from "./service/APIService";
import { getAuthToken, renewSession } from "./utils/authSession";
import StaffRoutes from "./StaffRoutes";
import "./staff.css";

async function verify() {
  if (!getAuthToken() || !isAdminRole(sessionStorage.getItem("userRole"))) throw new Error();
  await getAdminDashboard();
}

export default function StaffApp() {
  const [ready, setReady] = useState(false);
  const [busy, setBusy] = useState(true);
  const [message, setMessage] = useState("");
  useEffect(() => {
    const reset = () => setReady(false);
    window.addEventListener("oldb:logout", reset);
    window.addEventListener("oldb:session-expired", reset);
    if (getAuthToken()) verify().then(() => setReady(true)).catch(logout).finally(() => setBusy(false));
    else setBusy(false);
    const timer = setInterval(async () => {
      if (document.hidden) return;
      await renewSession();
      if (!getAuthToken()) reset();
    }, 60000);
    return () => {
      clearInterval(timer);
      window.removeEventListener("oldb:logout", reset);
      window.removeEventListener("oldb:session-expired", reset);
    };
  }, []);

  async function submit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setMessage("");
    try {
      await loginAccount({ email: form.get("email").trim(), password: form.get("password"), rememberMe: false });
      await verify();
      setReady(true);
    } catch {
      logout();
      setMessage("Giriş yapılamadı. Bağlantını, hesap bilgilerini ve yönetim yetkini kontrol et.");
    } finally {
      setBusy(false);
    }
  }
  if (ready) return <StaffRoutes onLogout={logout} />;
  return <main className="staff-login">
    <form className="staff-card" onSubmit={submit}>
      <small>OLDB · YÖNETİM</small>
      <h1>Yönetici girişi</h1>
      <label>E-posta<input name="email" type="email" required autoComplete="username" /></label>
      <label>Şifre<input name="password" type="password" required autoComplete="current-password" /></label>
      {message && <p role="alert">{message}</p>}
      <button disabled={busy} className="admin-btn primary">{busy ? "Kontrol ediliyor…" : "Giriş yap"}</button>
    </form>
  </main>;
}
