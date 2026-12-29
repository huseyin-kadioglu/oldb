import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { getStoreLinkGaps, resolveMediaUrl } from "../../service/APIService";

const StoreLinksAdminPage = () => {
  const navigate = useNavigate();
  const [missing, setMissing] = useState("ANY");
  const [items, setItems] = useState([]);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  const load = async (filter = missing) => {
    setBusy(true);
    setError(null);
    try {
      const data = await getStoreLinkGaps(filter, 150);
      setItems(data.items || []);
    } catch (e) {
      setError(e?.response?.data?.message || e.message || "Yüklenemedi");
    } finally {
      setBusy(false);
    }
  };

  useEffect(() => {
    load("ANY");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <div>
      <h1 style={{ marginTop: 0, fontFamily: "Georgia, serif" }}>Mağaza Bağlantıları</h1>
      <p className="admin-muted">
        Amazon TR / Kitapyurdu eksik kitapları filtrele. Doğrulanamayan URL ekleme —
        Catalog Editor üzerinden doğrulanmış ürün linki gir.
      </p>
      <div className="admin-actions">
        {[
          { id: "ANY", label: "Herhangi biri eksik" },
          { id: "AMAZON_TR", label: "Amazon eksik" },
          { id: "KITAPYURDU", label: "Kitapyurdu eksik" },
          { id: "BOTH", label: "İkisi de eksik" },
        ].map((opt) => (
          <button
            key={opt.id}
            type="button"
            className={`admin-btn${missing === opt.id ? " primary" : ""}`}
            disabled={busy}
            onClick={() => {
              setMissing(opt.id);
              load(opt.id);
            }}
          >
            {opt.label}
          </button>
        ))}
      </div>
      {error ? <p className="admin-muted">{error}</p> : null}
      <div className="admin-panel">
        <h2>{items.length} kitap</h2>
        <table className="admin-table">
          <thead>
            <tr>
              <th>Kapak</th>
              <th>Kitap</th>
              <th>ISBN</th>
              <th>Amazon</th>
              <th>Kitapyurdu</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((row) => (
              <tr key={row.bookId}>
                <td>
                  {row.coverUrl ? (
                    <img className="admin-cover" src={resolveMediaUrl(row.coverUrl)} alt="" />
                  ) : (
                    "—"
                  )}
                </td>
                <td>
                  <div>{row.title}</div>
                  <div className="admin-muted">{row.authorName || ""}</div>
                </td>
                <td>{row.isbn || "—"}</td>
                <td>{row.hasAmazonTr ? "Var" : "Yok"}</td>
                <td>{row.hasKitapyurdu ? "Var" : "Yok"}</td>
                <td>
                  <button
                    type="button"
                    className="admin-btn primary"
                    onClick={() => navigate(`/admin/books/${row.bookId}`)}
                  >
                    Link düzenle
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};

export default StoreLinksAdminPage;
