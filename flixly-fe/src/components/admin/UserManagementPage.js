import { useEffect, useState } from "react";
import {
  getAdminUsers,
  isAdminRole,
  resolveMediaUrl,
  updateAdminUserRole,
} from "../../service/APIService";

const ROLES = ["USER", "PRO", "MODERATOR", "ADMIN"];

const UserManagementPage = () => {
  const role = sessionStorage.getItem("userRole");
  const canEditRole = isAdminRole(role);
  const [users, setUsers] = useState([]);
  const [error, setError] = useState(null);
  const [busyId, setBusyId] = useState(null);

  const load = async () => {
    try {
      const data = await getAdminUsers();
      setUsers(Array.isArray(data) ? data : []);
    } catch (e) {
      setError(e?.response?.data?.message || e.message || "Kullanıcılar yüklenemedi");
    }
  };

  useEffect(() => {
    load();
  }, []);

  const changeRole = async (userId, nextRole) => {
    if (!canEditRole) return;
    setBusyId(userId);
    setError(null);
    try {
      await updateAdminUserRole(userId, nextRole);
      await load();
    } catch (e) {
      setError(e?.response?.data?.message || e.message || "Rol güncellenemedi");
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div>
      <h1 style={{ marginTop: 0, fontFamily: "Georgia, serif" }}>Kullanıcı Yönetimi</h1>
      <p className="admin-muted">
        Rol değişikliği yalnızca ADMIN. Avatar onayları ayrı ekranda.
      </p>
      {error ? <p className="admin-muted">{error}</p> : null}
      <div className="admin-panel">
        <table className="admin-table">
          <thead>
            <tr>
              <th>Avatar</th>
              <th>Kullanıcı</th>
              <th>E-posta</th>
              <th>Rol</th>
              <th>Durum</th>
              <th>Bekleyen avatar</th>
            </tr>
          </thead>
          <tbody>
            {users.map((u) => (
              <tr key={u.userId}>
                <td>
                  {u.avatarUrl ? (
                    <img
                      className="admin-cover"
                      style={{ borderRadius: "50%", width: 36, height: 36 }}
                      src={resolveMediaUrl(u.avatarUrl)}
                      alt=""
                    />
                  ) : (
                    "—"
                  )}
                </td>
                <td>{u.username}</td>
                <td>{u.email}</td>
                <td>
                  {canEditRole ? (
                    <select
                      value={u.role || "USER"}
                      disabled={busyId === u.userId}
                      onChange={(e) => changeRole(u.userId, e.target.value)}
                      style={{
                        background: "#111",
                        color: "#e8e0d0",
                        border: "1px solid rgba(255,255,255,0.2)",
                        borderRadius: 6,
                        padding: 6,
                      }}
                    >
                      {ROLES.map((r) => (
                        <option key={r} value={r}>
                          {r}
                        </option>
                      ))}
                    </select>
                  ) : (
                    u.role
                  )}
                </td>
                <td>{u.status ? "Aktif" : "Pasif"}</td>
                <td>{u.pendingAvatarUrl ? "Evet" : "—"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};

export default UserManagementPage;
