import { useEffect, useState } from "react";
import {
  createEditorialShelf,
  deleteEditorialShelf,
  getEditorialShelf,
  isAdminRole,
  listEditorialShelves,
  publishEditorialShelf,
  replaceEditorialShelfItems,
  resolveMediaUrl,
  searchEditorialShelfBooks,
  unpublishEditorialShelf,
  updateEditorialShelf,
} from "../../service/APIService";
import GenericMessageDialog from "../common/GenericMessageDialog";
import "../pages/CatalogEditor.css";

const emptyForm = {
  title: "",
  description: "",
  sortOrder: 0,
  startsOn: "",
  endsOn: "",
  collectionUrl: "",
  placement: "BOTH",
};

const EditorialShelvesAdmin = ({ area }) => {
  const blank = { ...emptyForm, placement: area || "BOTH" };
  const role = sessionStorage.getItem("userRole");
  const allowed = isAdminRole(role);
  const [shelves, setShelves] = useState([]);
  const [form, setForm] = useState(blank);
  const [editingId, setEditingId] = useState(null);
  const [items, setItems] = useState([]);
  const [query, setQuery] = useState("");
  const [hits, setHits] = useState([]);
  const [busy, setBusy] = useState(false);
  const [editingStatus, setEditingStatus] = useState("DRAFT");
  const [dialog, setDialog] = useState({ open: false, title: "", message: "" });

  const load = async () => {
    const data = await listEditorialShelves();
    setShelves(data?.items || []);
  };

  useEffect(() => {
    if (!allowed) return;
    load().catch((e) =>
      setDialog({ open: true, title: "Hata", message: e.message || "Raflar yüklenemedi." })
    );
  }, [allowed]);

  useEffect(() => {
    if (!allowed) return undefined;
    const q = String(query || "").trim();
    if (q.length < 2) {
      setHits([]);
      return undefined;
    }
    const handle = setTimeout(() => {
      searchEditorialShelfBooks(q)
        .then((data) => setHits(data.items || []))
        .catch((e) =>
          setDialog({ open: true, title: "Hata", message: e.message || "Arama başarısız." })
        );
    }, 280);
    return () => clearTimeout(handle);
  }, [allowed, query]);

  if (!allowed) {
    return (
      <div className="ce-page">
        <p>Bu sayfa yalnızca personel içindir.</p>
      </div>
    );
  }

  const payload = () => ({
    title: form.title,
    description: form.description,
    sortOrder: Number(form.sortOrder) || 0,
    startsOn: form.startsOn || null,
    endsOn: form.endsOn || null,
    collectionUrl: form.collectionUrl || null,
    placement: form.placement || "BOTH",
  });

  const save = async () => {
    setBusy(true);
    try {
      if (editingId) {
        await updateEditorialShelf(editingId, payload());
        await replaceEditorialShelfItems(
          editingId,
          items.map((item, index) => ({ bookId: item.bookId, position: index + 1 }))
        );
      } else {
        const created = await createEditorialShelf({
          ...payload(),
          items: items.map((item, index) => ({ bookId: item.bookId, position: index + 1 })),
        });
        setEditingId(created.id);
        setEditingStatus(created.status || "DRAFT");
      }
      await load();
      setDialog({ open: true, title: "Kaydedildi", message: "Raf kaydedildi." });
    } catch (e) {
      setDialog({ open: true, title: "Hata", message: e.message || "Kaydedilemedi." });
    } finally {
      setBusy(false);
    }
  };

  const openShelf = async (id) => {
    setBusy(true);
    try {
      const data = await getEditorialShelf(id);
      setEditingId(id);
      setEditingStatus(data.status || "DRAFT");
      setForm({
        title: data.title || "",
        description: data.description || "",
        sortOrder: data.sortOrder ?? 0,
        startsOn: data.startsOn || "",
        endsOn: data.endsOn || "",
        collectionUrl: data.collectionUrl || "",
        placement: data.placement || "BOTH",
      });
      setItems(data.items || []);
    } catch (e) {
      setDialog({ open: true, title: "Hata", message: e.message || "Raf açılamadı." });
    } finally {
      setBusy(false);
    }
  };

  const addBook = (hit) => {
    if (items.some((item) => item.bookId === hit.id)) return;
    setItems((current) => [
      ...current,
      {
        bookId: hit.id,
        title: hit.title,
        authorName: hit.authorName,
        coverUrl: hit.coverUrl,
        position: current.length + 1,
      },
    ]);
  };

  const move = (index, delta) => {
    const next = [...items];
    const target = index + delta;
    if (target < 0 || target >= next.length) return;
    const tmp = next[index];
    next[index] = next[target];
    next[target] = tmp;
    setItems(next);
  };

  return (
    <div>
      <h1 style={{ marginTop: 0, fontFamily: "Georgia, serif" }}>{area === "HOME" ? "Anasayfa vitrinleri" : area === "DISCOVER" ? "Keşfet koleksiyonları" : "Koleksiyonlar"}</h1>
      <p className="admin-muted">
        Yayınlanan ve tarih aralığındaki koleksiyonlar, seçilen yayın alanına göre Ana Sayfa,
        Keşfet veya her iki yerde görünür.
      </p>
      <div className="admin-panel">
        <h2>{editingId ? form.title || `Raf #${editingId}` : "Yeni raf"}</h2>
        {editingId ? (
          <p className="admin-muted">
            {editingStatus === "PUBLISHED"
              ? "Yayında. Bu liste seçilen alanda görünüyor."
              : editingStatus === "INACTIVE"
                ? "Yayından alındı. Hazır olunca yeniden yayınlayabilirsin."
                : "Taslak. Kitapları ekledikten sonra yayınla. Boş liste yayınlanamaz."}
          </p>
        ) : null}
        <div className="admin-actions" style={{ flexWrap: "wrap" }}>
          <input
            placeholder="Başlık"
            value={form.title}
            onChange={(e) => setForm({ ...form, title: e.target.value })}
          />
          <input
            placeholder="Açıklama"
            value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
          />
          <input
            type="number"
            placeholder="Sıra"
            value={form.sortOrder}
            onChange={(e) => setForm({ ...form, sortOrder: e.target.value })}
          />
          <input
            type="date"
            value={form.startsOn}
            onChange={(e) => setForm({ ...form, startsOn: e.target.value })}
          />
          <input
            type="date"
            value={form.endsOn}
            onChange={(e) => setForm({ ...form, endsOn: e.target.value })}
          />
          <select
            value={form.placement}
            onChange={(e) => setForm({ ...form, placement: e.target.value })}
          >
            <option value="HOME">Ana sayfa</option>
            <option value="DISCOVER">Keşfet</option>
            <option value="BOTH">Her ikisi</option>
          </select>
          <input
            placeholder="Doğrulanmış koleksiyon URL (isteğe bağlı)"
            value={form.collectionUrl}
            onChange={(e) => setForm({ ...form, collectionUrl: e.target.value })}
            style={{ minWidth: 280 }}
          />
        </div>
        <div className="admin-actions">
          <button type="button" className="admin-btn primary" onClick={save} disabled={busy}>
            Kaydet
          </button>
          {editingId ? (
            editingStatus === "PUBLISHED" ? (
              <button
                type="button"
                className="admin-btn"
                disabled={busy}
                onClick={async () => {
                  setBusy(true);
                  try {
                    const next = await unpublishEditorialShelf(editingId);
                    setEditingStatus(next?.status || "INACTIVE");
                    await load();
                  } catch (e) {
                    setDialog({ open: true, title: "Hata", message: e.message || "Yayından alınamadı." });
                  } finally {
                    setBusy(false);
                  }
                }}
              >
                Yayından al
              </button>
            ) : (
              <button
                type="button"
                className="admin-btn primary"
                disabled={busy || items.length === 0}
                onClick={async () => {
                  setBusy(true);
                  try {
                    await updateEditorialShelf(editingId, payload());
                    await replaceEditorialShelfItems(
                      editingId,
                      items.map((item, index) => ({ bookId: item.bookId, position: index + 1 }))
                    );
                    const next = await publishEditorialShelf(editingId);
                    setEditingStatus(next?.status || "PUBLISHED");
                    await load();
                  } catch (e) {
                    setDialog({ open: true, title: "Hata", message: e.message || "Yayınlanamadı." });
                  } finally {
                    setBusy(false);
                  }
                }}
              >
                Yayınla
              </button>
            )
          ) : null}
          <button
            type="button"
            className="admin-btn"
            onClick={() => {
              setEditingId(null);
              setEditingStatus("DRAFT");
              setForm(blank);
              setItems([]);
              setHits([]);
              setQuery("");
            }}
          >
            Yeni
          </button>
        </div>
        <h3 style={{ marginBottom: 8 }}>Listedeki kitaplar</h3>
        {items.length === 0 ? <p className="admin-muted">Henüz kitap yok. Aşağıdan ara ve ekle.</p> : null}
        <ol>
          {items.map((item, index) => (
            <li key={item.bookId} style={{ marginBottom: 8 }}>
              {item.coverUrl ? (
                <img className="admin-cover" src={resolveMediaUrl(item.coverUrl)} alt="" />
              ) : null}{" "}
              {item.title || item.bookId}
              <button type="button" className="admin-btn" onClick={() => move(index, -1)}>
                Yukarı
              </button>
              <button type="button" className="admin-btn" onClick={() => move(index, 1)}>
                Aşağı
              </button>
              <button
                type="button"
                className="admin-btn"
                onClick={() => setItems(items.filter((row) => row.bookId !== item.bookId))}
              >
                Çıkar
              </button>
            </li>
          ))}
        </ol>
        <h3 style={{ marginBottom: 8 }}>Kitap ara</h3>
        <div className="admin-actions">
          <input
            placeholder="Kitap adı yazarak ara"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            style={{ minWidth: 280 }}
          />
        </div>
        {query.trim().length > 0 && query.trim().length < 2 ? (
          <p className="admin-muted">Aramak için en az 2 karakter yaz.</p>
        ) : null}
        {hits.length > 0 ? (
          <ul>
            {hits.map((hit) => {
              const already = items.some((item) => item.bookId === hit.id);
              return (
                <li key={hit.id} style={{ marginBottom: 8 }}>
                  {hit.coverUrl ? (
                    <img className="admin-cover" src={resolveMediaUrl(hit.coverUrl)} alt="" />
                  ) : null}{" "}
                  {hit.title} {hit.authorName ? `· ${hit.authorName}` : ""}{" "}
                  <button
                    type="button"
                    className="admin-btn"
                    disabled={already}
                    onClick={() => addBook(hit)}
                  >
                    {already ? "Eklendi" : "Ekle"}
                  </button>
                </li>
              );
            })}
          </ul>
        ) : null}
      </div>
      <div className="admin-panel">
        <h2>Kayıtlı raflar</h2>
        <table className="admin-table">
          <thead>
            <tr>
              <th>Sıra</th>
              <th>Başlık</th>
              <th>Durum</th>
              <th>Alan</th>
              <th>Kitap</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {shelves.filter(s => !area || (s.placement || "BOTH") === "BOTH" || s.placement === area).map((shelf) => (
              <tr
                key={shelf.id}
                onClick={() => openShelf(shelf.id)}
                style={{ cursor: "pointer" }}
              >
                <td>{shelf.sortOrder}</td>
                <td>{shelf.title}</td>
                <td>
                  {shelf.status === "PUBLISHED"
                    ? "Yayında"
                    : shelf.status === "INACTIVE"
                      ? "Yayından alındı"
                      : "Taslak"}
                </td>
                <td>
                  {shelf.placement === "HOME"
                    ? "Ana sayfa"
                    : shelf.placement === "DISCOVER"
                      ? "Keşfet"
                      : "Her ikisi"}
                </td>
                <td>{shelf.itemCount}</td>
                <td>
                  <button
                    type="button"
                    className="admin-btn"
                    onClick={(event) => {
                      event.stopPropagation();
                      openShelf(shelf.id);
                    }}
                  >
                    Aç
                  </button>
                  <button
                    type="button"
                    className="admin-btn"
                    onClick={async (event) => {
                      event.stopPropagation();
                      await deleteEditorialShelf(shelf.id);
                      if (editingId === shelf.id) {
                        setEditingId(null);
                        setEditingStatus("DRAFT");
                        setItems([]);
                      }
                      await load();
                    }}
                  >
                    Sil
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <GenericMessageDialog
        open={dialog.open}
        title={dialog.title}
        message={dialog.message}
        onClose={() => setDialog({ ...dialog, open: false })}
      />
    </div>
  );
};

export default EditorialShelvesAdmin;
