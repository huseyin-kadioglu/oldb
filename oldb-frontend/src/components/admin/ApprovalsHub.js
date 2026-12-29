import { useNavigate } from "react-router-dom";

/** Thin hub — existing BookApproval / AuthorApproval screens stay as source of truth. */
const ApprovalsHub = () => {
  const navigate = useNavigate();
  return (
    <div>
      <h1 style={{ marginTop: 0, fontFamily: "Georgia, serif" }}>Kitap / Yazar Onayları</h1>
      <p className="admin-muted">Kullanıcı katkı kuyrukları — mevcut backend onay uçlarına bağlı.</p>
      <div className="admin-actions">
        <button type="button" className="admin-btn primary" onClick={() => navigate("/admin/approvals/books")}>
          Kitap onayları
        </button>
        <button type="button" className="admin-btn primary" onClick={() => navigate("/admin/approvals/authors")}>
          Yazar onayları
        </button>
      </div>
    </div>
  );
};

export default ApprovalsHub;
