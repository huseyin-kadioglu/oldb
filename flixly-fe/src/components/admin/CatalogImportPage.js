import { useMemo, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
  importOpenLibraryWork,
  resolveMediaUrl,
  searchOpenLibrary,
} from "../../service/APIService";

const CatalogImportPage = () => {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const initialQ = params.get("q") || "";
  const [query, setQuery] = useState(initialQ);
  const [items, setItems] = useState([]);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState(null);
  const [preview, setPreview] = useState(null);

  const hint = useMemo(
    () =>
      "Dry-run varsayılan. APPLY yalnızca açık onayla çalışır; mevcut manuel alanlar FieldGuard ile korunur.",
    []
  );

  const runSearch = async () => {
    if (!query.trim()) return;
    setBusy(true);
    setMessage(null);
    setPreview(null);
    try {
      const data = await searchOpenLibrary(query.trim(), 20);
      setItems(data.items || []);
      if (!(data.items || []).length) setMessage("Sonuç yok.");
    } catch (e) {
      setMessage(e?.response?.data?.message || e.message || "Arama başarısız");
    } finally {
      setBusy(false);
    }
  };

  const dryRun = async (workKey) => {
    setBusy(true);
    setMessage(null);
    try {
      const data = await importOpenLibraryWork(workKey, true);
      setPreview(data);
    } catch (e) {
      setMessage(e?.response?.data?.message || e.message || "Önizleme başarısız");
    } finally {
      setBusy(false);
    }
  };

  const applyImport = async (workKey) => {
    if (!window.confirm("Bu kaydı kataloğa eklemek/güncellemek istiyor musunuz? (APPLY)")) return;
    setBusy(true);
    setMessage(null);
    try {
      const data = await importOpenLibraryWork(workKey, false);
      setPreview(data);
      setMessage(
        data.action === "CREATED"
          ? `Eklendi (kitap #${data.bookId})`
          : data.action === "UPDATED"
            ? `Güncellendi (kitap #${data.bookId})`
            : `İşlem: ${data.action}`
      );
      if (data.bookId) {
        navigate(`/admin/books/${data.bookId}`);
      }
    } catch (e) {
      setMessage(e?.response?.data?.message || e.message || "Import başarısız");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <h1 style={{ marginTop: 0, fontFamily: "Georgia, serif" }}>Katalog Import</h1>
      <p className="admin-muted">{hint}</p>
      <div className="admin-actions">
        <input
          className="admin-input"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Kitap veya yazar ara (Open Library)"
          onKeyDown={(e) => e.key === "Enter" && runSearch()}
        />
        <button type="button" className="admin-btn primary" disabled={busy} onClick={runSearch}>
          Ara
        </button>
      </div>
      {message ? <p className="admin-muted">{message}</p> : null}
      {preview ? (
        <div className="admin-panel">
          <h2>Önizleme / sonuç</h2>
          <pre style={{ whiteSpace: "pre-wrap", fontSize: 12, color: "#d9d0c0" }}>
            {JSON.stringify(preview, null, 2)}
          </pre>
        </div>
      ) : null}
      <div className="admin-panel">
        <h2>Sonuçlar</h2>
        <table className="admin-table">
          <thead>
            <tr>
              <th>Kapak</th>
              <th>Başlık</th>
              <th>Yazar</th>
              <th>Yıl</th>
              <th>Durum</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((item) => (
              <tr key={item.workKey}>
                <td>
                  {item.coverUrl ? (
                    <img className="admin-cover" src={resolveMediaUrl(item.coverUrl)} alt="" />
                  ) : (
                    "—"
                  )}
                </td>
                <td>{item.title}</td>
                <td>{item.authorName || "—"}</td>
                <td>{item.year || "—"}</td>
                <td>
                  {item.alreadyInCatalog
                    ? `Katalogda (#${item.existingBookId})`
                    : "Yeni"}
                </td>
                <td>
                  <div className="admin-actions">
                    <button
                      type="button"
                      className="admin-btn"
                      disabled={busy}
                      onClick={() => dryRun(item.workKey)}
                    >
                      Dry-run
                    </button>
                    <button
                      type="button"
                      className="admin-btn primary"
                      disabled={busy}
                      onClick={() => applyImport(item.workKey)}
                    >
                      APPLY
                    </button>
                    {item.existingBookId ? (
                      <button
                        type="button"
                        className="admin-btn"
                        onClick={() => navigate(`/admin/books/${item.existingBookId}`)}
                      >
                        Düzenle
                      </button>
                    ) : null}
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};

export default CatalogImportPage;
