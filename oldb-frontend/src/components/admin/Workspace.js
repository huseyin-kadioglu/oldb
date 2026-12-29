import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { getAuthors, getBooks, createCatalogAuthor, getCatalogAuthor, updateCatalogAuthor, resolveMediaUrl } from "../../service/APIService";

export function Directory({ authors = false }) {
  const [rows, setRows] = useState(null);
  const [query, setQuery] = useState("");
  const [error, setError] = useState(false);
  const base = authors ? "/admin/authors" : "/admin/books";
  useEffect(() => {
    (authors ? getAuthors() : getBooks().then(data => data.books))
      .then(setRows).catch(() => setError(true));
  }, [authors]);
  const term = query.trim().toLocaleLowerCase("tr");
  const results = rows?.filter(r => [r.id, r.name, r.title, r.authorName, r.isbn]
    .join(" ").toLocaleLowerCase("tr").includes(term));
  return <section className="staff-list">
    <header><h1>{authors ? "Yazarlar" : "Kitaplar"}</h1>
      <Link className="admin-btn primary" to={base + "/new"}>{authors ? "+ Yazar ekle" : "+ Kitap ekle"}</Link>
    </header>
    <input className="admin-input" type="search" aria-label="Katalogda ara" placeholder={authors ? "İsim veya kayıt numarası" : "Kitap adı, ISBN veya kayıt numarası"}
      value={query} onChange={e => setQuery(e.target.value)} />
    <p className="admin-muted">{error ? "Liste alınamadı." : results ? results.length + " kayıt" : "Yükleniyor…"}</p>
    {results?.map(r => <Link className="staff-row" key={r.id} to={base + "/" + r.id}>
      {r.coverUrl || r.portrait ? <img loading="lazy" alt="" className="admin-cover" src={resolveMediaUrl(r.coverUrl || r.portrait)} /> : <span className="admin-cover" />}
      <div><strong>{r.name || r.title}</strong><br/><small>#{r.id} · {authors ? r.country : r.isbn}</small></div>
      <span>Düzenle →</span>
    </Link>)}
  </section>;
}

export function AuthorForm() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [record, setRecord] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => {
    let active = true;
    setRecord(null);
    setError("");
    if (id === "new") setRecord({});
    else getCatalogAuthor(id).then(r => { if (active) setRecord(r); })
      .catch(() => { if (active) setError("Yazar yüklenemedi."); });
    return () => { active = false; };
  }, [id]);
  async function save(event) {
    event.preventDefault();
    const item = Object.fromEntries(new FormData(event.currentTarget));
    for (const field of ["birthYear", "deathYear"]) {
      if (!item[field] && record[field] != null) return setError("Kayıtlı yıl bu formdan silinemiyor.");
      item[field] = item[field] ? Number(item[field]) : null;
    }
    if (!item.name.trim()) return setError("Yazar adı gerekli.");
    if (item.birthYear != null && item.deathYear != null && item.deathYear < item.birthYear)
      return setError("Ölüm yılı doğum yılından önce olamaz.");
    if (item.portrait && !/^(https?:\/\/|\/uploads\/)/i.test(item.portrait)) return setError("Fotoğraf adresini kontrol et.");
    setBusy(true);
    try {
      if (id === "new") await createCatalogAuthor(item);
      else await updateCatalogAuthor(id, item);
      navigate("/admin/authors");
    } catch (e) {
      setError(e.message || "Kayıt başarısız.");
      setBusy(false);
    }
  }
  return <section>
    <Link to="/admin/authors">← Yazarlar</Link>
    <h1>{id === "new" ? "Yeni yazar" : "Yazarı düzenle"}</h1>
    {error && <p role="alert">{error}</p>}
    {record && <form className="staff-card" onSubmit={save}>
      <label>Ad soyad<input required name="name" defaultValue={record.name} /></label>
      <label>Ülke<input name="country" defaultValue={record.country} /></label>
      <label>Doğum yılı<input type="number" name="birthYear" defaultValue={record.birthYear} /></label>
      <label>Ölüm yılı<input type="number" name="deathYear" defaultValue={record.deathYear} /></label>
      <label>Fotoğraf adresi<input name="portrait" defaultValue={record.portrait} /></label>
      <label>Biyografi<textarea rows="7" name="description" defaultValue={record.description} /></label>
      <button disabled={busy} className="admin-btn primary">{busy ? "Kaydediliyor…" : "Kaydet"}</button>
    </form>}
  </section>;
}

export function Database() {
  return <section className="staff-card">
    <small>POSTGRESQL · CANLI</small>
    <h1>Veritabanı</h1>
    <p>pgAdmin için bilgisayarında SSH tünelini aç. Bağlantı sırasında terminal açık kalmalı.</p>
    <code>ssh -N -L 127.0.0.1:5050:127.0.0.1:5050 -i "$HOME\.ssh\oldb" oldb@server.oldb.tr</code>
    <a className="admin-btn primary" href="http://127.0.0.1:5050/" target="_blank" rel="noopener noreferrer">pgAdmin’i aç ↗</a>
    <p>Sunucu adı <b>db</b> · Port 5432 · Veritabanı oldb_prod</p>
    <p>Manuel düzenleme öncesinde yedeği kontrol et. Uygulama kuralları doğrudan SQL değişikliklerinde çalışmaz.</p>
  </section>;
}
