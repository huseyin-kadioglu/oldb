import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  createBestsellerList,
  deleteBestsellerList,
  getBestsellerList,
  getBestsellerMissingBooks,
  isStaffRole,
  listBestsellerLists,
  publishBestsellerList,
  replaceBestsellerItems,
  unpublishBestsellerList,
  updateBestsellerList,
} from "../../service/APIService";
import GenericMessageDialog from "../common/GenericMessageDialog";
import "./CatalogEditor.css";

const emptyForm = {
  listType: "WEEKLY",
  title: "",
  sourceName: "",
  sourceUrl: "",
  periodStart: "",
  periodEnd: "",
};

const BestsellerAdmin = () => {
  const navigate = useNavigate();
  const role = sessionStorage.getItem("userRole");
  const allowed = isStaffRole(role);

  const [lists, setLists] = useState([]);
  const [form, setForm] = useState(emptyForm);
  const [editingId, setEditingId] = useState(null);
  const [itemsText, setItemsText] = useState("");
  const [missing, setMissing] = useState([]);
  const [busy, setBusy] = useState(false);
  const [dialog, setDialog] = useState({ open: false, title: "", message: "" });

  const load = async () => {
    const data = await listBestsellerLists();
    setLists(data?.items || []);
  };

  useEffect(() => {
    if (!allowed) return;
    load().catch((e) =>
      setDialog({ open: true, title: "Hata", message: e.message || "Listeler yüklenemedi." })
    );
  }, [allowed]);

  if (!allowed) {
    return (
      <div className="ce-page">
        <p>Bu sayfa yalnızca personel içindir.</p>
      </div>
    );
  }

  const parseItems = () => {
    // lines: rank,bookId
    return itemsText
      .split("\n")
      .map((line) => line.trim())
      .filter(Boolean)
      .map((line) => {
        const [rank, bookId] = line.split(/[,;\s]+/).map((p) => p.trim());
        return { rank: Number(rank), bookId: Number(bookId) };
      });
  };

  const saveMeta = async () => {
    setBusy(true);
    try {
      const payload = {
        ...form,
        periodStart: form.periodStart,
        periodEnd: form.periodEnd,
      };
      let saved;
      if (editingId) {
        saved = await updateBestsellerList(editingId, payload);
      } else {
        saved = await createBestsellerList(payload);
        setEditingId(saved.id);
      }
      if (itemsText.trim()) {
        saved = await replaceBestsellerItems(saved.id, parseItems());
      }
      setMissing(saved.missingBookIds || []);
      await load();
      setDialog({ open: true, title: "Kaydedildi", message: "Liste güncellendi." });
    } catch (e) {
      setDialog({ open: true, title: "Hata", message: e.message || "Kayıt başarısız." });
    } finally {
      setBusy(false);
    }
  };

  const openList = async (id) => {
    setBusy(true);
    try {
      const detail = await getBestsellerList(id);
      setEditingId(detail.id);
      setForm({
        listType: detail.listType,
        title: detail.title || "",
        sourceName: detail.sourceName || "",
        sourceUrl: detail.sourceUrl || "",
        periodStart: detail.periodStart || "",
        periodEnd: detail.periodEnd || "",
      });
      setItemsText(
        (detail.items || [])
          .map((item) => `${item.rank},${item.bookId}`)
          .join("\n")
      );
      setMissing(detail.missingBookIds || []);
    } catch (e) {
      setDialog({ open: true, title: "Hata", message: e.message });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="ce-page">
      <div className="ce-header">
        <div>
          <h1>Çok satanlar</h1>
          <p className="ce-sub">
            Harici kaynak listelerini manuel yönetin. Sıra uydurma veya scraping yok.
            Farklı satış kaynaklarından derlenen seçkiler uygulamada doğrulanmış ortak satış
            sıralaması olarak gösterilmez; kaynak, yöntem ve tarih ayrı yazılır.
          </p>
        </div>
        <button type="button" className="ce-link-btn" onClick={() => navigate("/admin/books")}>
          ← Katalog Editörü
        </button>
      </div>

      <div className="ce-panel">
        <h2 className="ce-section-title">Mevcut listeler</h2>
        {lists.length === 0 ? (
          <p className="ce-sub">Henüz liste yok.</p>
        ) : (
          <ul className="ce-dup-list">
            {lists.map((list) => (
              <li key={list.id}>
                <button type="button" className="ce-link-btn" onClick={() => openList(list.id)}>
                  #{list.id} {list.title} · {list.listType} · {list.status} · {list.itemCount} kitap
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="ce-panel">
        <h2 className="ce-section-title">{editingId ? `Liste #${editingId}` : "Yeni liste"}</h2>
        <div className="ce-grid">
          <label>
            Tür
            <select
              value={form.listType}
              onChange={(e) => setForm((f) => ({ ...f, listType: e.target.value }))}
            >
              <option value="WEEKLY">Haftalık</option>
              <option value="MONTHLY">Aylık</option>
            </select>
          </label>
          <label>
            Başlık
            <input
              value={form.title}
              onChange={(e) => setForm((f) => ({ ...f, title: e.target.value }))}
            />
          </label>
          <label>
            Kaynak adı
            <input
              value={form.sourceName}
              onChange={(e) => setForm((f) => ({ ...f, sourceName: e.target.value }))}
            />
          </label>
          <label>
            Kaynak URL
            <input
              value={form.sourceUrl}
              onChange={(e) => setForm((f) => ({ ...f, sourceUrl: e.target.value }))}
            />
          </label>
          <label>
            Başlangıç
            <input
              type="date"
              value={form.periodStart}
              onChange={(e) => setForm((f) => ({ ...f, periodStart: e.target.value }))}
            />
          </label>
          <label>
            Bitiş
            <input
              type="date"
              value={form.periodEnd}
              onChange={(e) => setForm((f) => ({ ...f, periodEnd: e.target.value }))}
            />
          </label>
        </div>
        <label>
          Kitap sıralaması (her satır: sıra,kitapId)
          <textarea
            rows={8}
            value={itemsText}
            onChange={(e) => setItemsText(e.target.value)}
            placeholder={"1,12\n2,45\n3,88"}
          />
        </label>
        {missing.length > 0 && (
          <div className="ce-sub">
            <p>
              Katalogda olmayan kitap ID&apos;leri ({missing.length}): {missing.join(", ")}.
            </p>
            <p>
              Bu ID&apos;ler listede referans edilmiş ama katalogda yok. Başlık/ISBN biliyorsan Open Library
              aramasıyla ekle; yoksa Catalog Editor ile oluştur.
            </p>
            <button
              type="button"
              className="ce-link-btn"
              onClick={() => navigate("/admin/import")}
            >
              Katalog Import
            </button>
            <button type="button" className="ce-link-btn" onClick={() => navigate("/admin/books")}>
              Catalog Editor
            </button>
          </div>
        )}
        <div className="ce-isbn-preview-actions">
          <button type="button" className="ce-primary" disabled={busy} onClick={saveMeta}>
            Kaydet
          </button>
          {editingId && (
            <>
              <button
                type="button"
                className="ce-primary"
                disabled={busy}
                onClick={async () => {
                  try {
                    await publishBestsellerList(editingId);
                    await load();
                    setDialog({ open: true, title: "Yayında", message: "Liste yayınlandı." });
                  } catch (e) {
                    setDialog({ open: true, title: "Hata", message: e.message });
                  }
                }}
              >
                Yayına al
              </button>
              <button
                type="button"
                className="ce-link-btn"
                disabled={busy}
                onClick={async () => {
                  await unpublishBestsellerList(editingId);
                  await load();
                }}
              >
                Taslağa al
              </button>
              <button
                type="button"
                className="ce-link-btn"
                disabled={busy}
                onClick={async () => {
                  const report = await getBestsellerMissingBooks(editingId);
                  setMissing(report.missingBookIds || []);
                }}
              >
                Eksikleri raporla
              </button>
              <button
                type="button"
                className="ce-link-btn"
                disabled={busy}
                onClick={async () => {
                  await deleteBestsellerList(editingId);
                  setEditingId(null);
                  setForm(emptyForm);
                  setItemsText("");
                  setMissing([]);
                  await load();
                }}
              >
                Sil
              </button>
              <button
                type="button"
                className="ce-link-btn"
                onClick={() => {
                  setEditingId(null);
                  setForm(emptyForm);
                  setItemsText("");
                  setMissing([]);
                }}
              >
                Yeni liste
              </button>
            </>
          )}
        </div>
      </div>

      <GenericMessageDialog
        open={dialog.open}
        title={dialog.title}
        message={dialog.message}
        onClose={() => setDialog({ open: false, title: "", message: "" })}
      />
    </div>
  );
};

export default BestsellerAdmin;
