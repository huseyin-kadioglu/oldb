import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  getAdminReports,
  isStaffRole,
  resolveAdminReport,
} from "../../service/APIService";
import "./ReportsModeration.css";

const ReportsModeration = () => {
  const navigate = useNavigate();
  const [reports, setReports] = useState([]);
  const [loading, setLoading] = useState(true);
  const [message, setMessage] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const allowed = isStaffRole(sessionStorage.getItem("userRole"));

  useEffect(() => {
    if (!allowed) {
      setMessage("Bu sayfa yalnızca personel içindir.");
      setTimeout(() => navigate("/"), 1500);
      return;
    }
    loadReports();
  }, [allowed, navigate]);

  const loadReports = async () => {
    setLoading(true);
    try {
      const data = await getAdminReports("PENDING");
      setReports(data || []);
    } catch (err) {
      console.error(err);
      setMessage("Şikâyetler yüklenemedi.");
    } finally {
      setLoading(false);
    }
  };

  const act = async (id, action) => {
    setBusyId(id);
    try {
      await resolveAdminReport(id, { action });
      setReports((prev) => prev.filter((r) => r.id !== id));
      setMessage(
        action === "REJECT"
          ? "Şikâyet reddedildi."
          : action === "REMOVE_CONTENT"
            ? "İçerik kaldırıldı."
            : "Şikâyet çözüldü olarak işaretlendi."
      );
    } catch (err) {
      setMessage(err?.message || "İşlem başarısız.");
    } finally {
      setBusyId(null);
      setTimeout(() => setMessage(null), 2500);
    }
  };

  return (
    <div className="page-layout">
      <main className="page-main">
        <div className="reports-page">
          <div className="reports-hero">
            <div className="reports-nav-grid">
              <a className="reports-nav-tile" href="/admin/approvals/books">
                <span className="reports-nav-icon" aria-hidden="true">📖</span>
                Kitap katkıları
              </a>
              <a className="reports-nav-tile" href="/admin/approvals/authors">
                <span className="reports-nav-icon" aria-hidden="true">👥</span>
                Yazar katkıları
              </a>
              <a className="reports-nav-tile" href="/admin/avatars">
                <span className="reports-nav-icon" aria-hidden="true">🖼</span>
                Avatar onayları
              </a>
              <a className="reports-nav-tile is-active" href="/admin/reports">
                <span className="reports-nav-icon" aria-hidden="true">⚑</span>
                Şikâyetler
              </a>
            </div>
            <span className="reports-admin-badge">Admin</span>
          </div>

          <h2 className="reports-section-title">Bekleyen şikâyetler</h2>
          {message && <div className="reports-banner">{message}</div>}
          {loading && <p className="reports-status">Yükleniyor...</p>}
          {!loading && reports.length === 0 && (
            <div className="reports-empty">Bekleyen şikâyet yok.</div>
          )}

          <div className="reports-list">
            {reports.map((report) => (
              <article key={report.id} className="report-card">
                <div className="report-card-head">
                  <span className="report-status-badge">Bekliyor</span>
                  <span className="report-context">
                    {report.contentContext || report.targetType}
                  </span>
                </div>
                <h3 className="report-title">
                  {report.relatedBookTitle || report.reportedUsername || "İçerik"}
                </h3>
                <p className="report-meta">
                  {report.reportedUsername ? `@${report.reportedUsername}` : "—"}
                  {report.contentContext ? ` · ${report.contentContext}` : ""}
                </p>
                {report.contentSnapshot ? (
                  <div className="report-body">{report.contentSnapshot}</div>
                ) : null}
                <p className="report-reason">
                  Şikâyet nedeni: {report.reasonLabel || report.reason}
                </p>
                <div className="report-actions">
                  {report.targetType === "COMMENT" ? (
                    <button
                      type="button"
                      className="report-btn report-btn--danger"
                      disabled={busyId === report.id}
                      onClick={() => act(report.id, "REMOVE_CONTENT")}
                    >
                      Yorumu kaldır
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="report-btn report-btn--danger"
                      disabled={busyId === report.id}
                      onClick={() => act(report.id, "RESOLVE")}
                    >
                      Çözüldü
                    </button>
                  )}
                  <button
                    type="button"
                    className="report-btn report-btn--ghost"
                    disabled={busyId === report.id}
                    onClick={() => act(report.id, "REJECT")}
                  >
                    Şikâyeti reddet
                  </button>
                </div>
              </article>
            ))}
          </div>
        </div>
      </main>
    </div>
  );
};

export default ReportsModeration;
