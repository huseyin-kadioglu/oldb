import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { getAdminDashboard } from "../../service/APIService";

const AdminDashboard = () => {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    getAdminDashboard()
      .then(setData)
      .catch((e) => setError(e?.response?.data?.message || e.message || "Yüklenemedi"));
  }, []);

  if (error) {
    return <p className="admin-muted">{error}</p>;
  }
  if (!data) {
    return <p className="admin-muted">Yükleniyor…</p>;
  }

  const pendingApprovals =
    (data.pendingBookApprovals || 0) +
    (data.pendingAuthorApprovals || 0) +
    (data.pendingAvatarApprovals || 0);

  const cards = [
    { label: "Kitaplar", value: data.bookCount, to: "/admin/books" },
    { label: "Yazarlar", value: data.authorCount, to: "/admin/authors" },
    { label: "Eksik kapak", value: data.missingCoverCount, to: "/admin/books" },
    { label: "Mağaza linki olan kitap", value: data.booksWithStoreLinks, to: "/admin/store-links" },
    { label: "Bekleyen onaylar", value: pendingApprovals, to: "/admin/approvals" },
    { label: "Açık şikâyetler", value: data.openReports, to: "/admin/reports" },
  ];

  return (
    <div>
      <h1 style={{ marginTop: 0, fontFamily: "Georgia, serif" }}>Genel Bakış</h1>
      <p className="admin-muted">Yalnızca canlı katalog ve moderasyon sayıları.</p>
      <div className="admin-stat-row">
        {cards.map((card) => (
          <button
            key={card.label}
            type="button"
            className="admin-stat-card"
            style={{ cursor: "pointer", textAlign: "left" }}
            onClick={() => navigate(card.to)}
          >
            <span className="label">{card.label}</span>
            <span className="value">{card.value ?? 0}</span>
          </button>
        ))}
      </div>
      <div className="admin-panel">
        <h2>Hızlı erişim</h2>
        <div className="admin-actions">
          <button type="button" className="admin-btn primary" onClick={() => navigate("/admin/import")}>
            Open Library ara
          </button>
          <button type="button" className="admin-btn" onClick={() => navigate("/admin/store-links")}>
            Eksik mağaza linkleri
          </button>
          <button type="button" className="admin-btn" onClick={() => navigate("/admin/avatars")}>
            Avatar onayları ({data.pendingAvatarApprovals || 0})
          </button>
        </div>
      </div>
    </div>
  );
};

export default AdminDashboard;
