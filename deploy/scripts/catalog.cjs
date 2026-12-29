// Node 18+, Docker CLI and PostgreSQL 17. No database password in arguments.
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { createHash } = require('node:crypto');
const assert = require('node:assert/strict');

const columns = {
  authors: 'id name birth_year death_year nobel_year won_nobel_prize description country open_library_key portrait source source_ref manually_edited_fields',
  translators: 'id name',
  books: 'id author_id translator_id publisher_id title original_title description language original_language genres isbn publication_year page_count cover_url open_library_key editor_choice is_won_nobel_prize new_release weekly_pick created_at updated_at source source_ref manually_edited_fields',
  book_identifiers: 'id book_id id_type id_value preferred created_at',
  bestseller_lists: 'id list_type title source_name source_url period_start period_end status created_at updated_at',
  bestseller_list_items: 'id list_id book_id rank_position created_at',
  editorial_shelves: 'id title description sort_order starts_on ends_on status collection_url placement created_at updated_at',
  editorial_shelf_items: 'id shelf_id book_id position created_at',
  book_store_links: 'id book_id store_code product_url isbn active created_at updated_at price_amount price_currency price_fetched_at',
};
const names = Object.keys(columns);
const fields = table => columns[table].split(' ');
const hash = bytes => createHash('sha256').update(bytes).digest('hex');

function query({container, database, user}, input) {
  for (const arg of [container, database, user]) assert.match(arg, /^[a-zA-Z0-9_][a-zA-Z0-9_.-]*$/);
  return execFileSync('docker', ['exec', '-i', '-e', 'PGCLIENTENCODING=UTF8', container,
    'psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-U', user, '-d', database],
    {input, encoding:'utf8', maxBuffer:256*1024*1024, stdio:['pipe','pipe','pipe']}).trim();
}

function check(data) {
  assert.deepEqual(Object.keys(data).sort(), ['media','rows','version']);
  assert.equal(data.version, 1);
  assert.deepEqual(Object.keys(data.rows).sort(), [...names].sort());
  const media = new Set();
  for (const name of names) {
    assert(Array.isArray(data.rows[name]));
    const keys = fields(name).sort();
    for (const row of data.rows[name]) {
      assert.deepEqual(Object.keys(row).sort(), keys);
      assert.match(row.id, /^[1-9][0-9]*$/);
      for (const key of ['cover_url','portrait','product_url','source_url','collection_url']) {
        const value = row[key];
        if (!value) continue;
        if (/^\/uploads\/(covers|portraits)\/[a-zA-Z0-9_-]+\.(jpg|jpeg|webp|png|avif)$/i.test(value)) {
          assert(key === 'cover_url' || key === 'portrait');
          media.add(value.slice('/uploads/'.length));
          continue;
        }
        const url = new URL(value);
        assert(['http:', 'https:'].includes(url.protocol) && !url.username && !url.password &&
          !/^(localhost|127\.|0\.0\.0\.0|\[::1\])/i.test(url.hostname) &&
          !decodeURIComponent(url.pathname).toLowerCase().includes('/uploads/avatars/'),
          'Review URL in ' + name + ' #' + row.id);
      }
    }
  }
  assert(data.rows.books.length, 'Empty catalog');
  for (const [child,key,parent] of [
    ['books','author_id','authors'], ['books','translator_id','translators'],
    ['editorial_shelf_items','shelf_id','editorial_shelves'],
    ['bestseller_list_items','list_id','bestseller_lists'],
    ...['book_identifiers','editorial_shelf_items','bestseller_list_items','book_store_links']
      .map(t => [t,'book_id','books'])
  ]) {
    const ids = new Set(data.rows[parent].map(row => row.id));
    for (const row of data.rows[child]) {
      if (row[key] !== null) assert(ids.has(row[key]), 'Broken reference: ' + child + '.' + key);
    }
  }
  return [...media].sort();
}

function readFile(root, rel) {
  const base = fs.realpathSync(root);
  const file = path.join(base, rel);
  assert.equal(fs.realpathSync(file), file, 'Unexpected media link');
  return fs.readFileSync(file);
}

function exportCatalog(db, dir, uploads) {
  const selects = names.map(name => {
    const list = fields(name).map(k => /(^id$|_id$|^price_amount$)/.test(k) ? k+'::text AS '+k : k);
    return "'" + name + "', (SELECT coalesce(json_agg(r),'[]') FROM (SELECT " +
      list.join(',') + ' FROM public.' + name + ' ORDER BY public.' + name + '.id) r)';
  });
  const rows = JSON.parse(query(db, 'BEGIN READ ONLY; SELECT json_build_object(' + selects.join(',') + '); COMMIT;'));
  const data = {version:1, rows, media:{}};
  const files = check(data);
  if (files.length) assert(uploads, 'Specify source uploads directory');
  fs.mkdirSync(dir, {mode:0o700});
  for (const rel of files) {
    const bytes = readFile(uploads, rel);
    const target = path.join(dir,'uploads',rel);
    fs.mkdirSync(path.dirname(target), {recursive:true});
    fs.writeFileSync(target, bytes, {flag:'wx'});
    data.media[rel] = hash(bytes);
  }
  fs.writeFileSync(path.join(dir,'catalog.json'), JSON.stringify(data), {flag:'wx', mode:0o600});
  return data;
}

function importCatalog(db, dir, apply=false) {
  const data = JSON.parse(fs.readFileSync(path.join(dir,'catalog.json'),'utf8'));
  const files = check(data);
  assert.deepEqual(Object.keys(data.media).sort(), files);
  for (const file of files) {
    assert.equal(hash(readFile(path.join(dir,'uploads'),file)), data.media[file], 'Media mismatch');
  }
  const tables = names.map(t => 'public.' + t).join(',');
  let sql = "BEGIN; SET LOCAL lock_timeout='5s'; LOCK TABLE "+tables+" IN ACCESS EXCLUSIVE MODE;\n";
  for (const name of names) {
    const table = 'public.'+name;
    const list = fields(name).join(',');
    // Never interpolate catalog text into executable SQL.
    const encoded = Buffer.from(JSON.stringify(data.rows[name])).toString('base64');
    sql += 'DO $$ BEGIN IF EXISTS (SELECT FROM '+table+') THEN RAISE EXCEPTION \'Nonempty '+name+'\'; END IF; END $$;\n';
    sql += 'INSERT INTO '+table+' ('+list+') SELECT '+list+' FROM json_populate_recordset(NULL::'+table+
      ",convert_from(decode('"+encoded+"','base64'),'UTF8')::json);\n";
    const sequence = name === 'books' ? "'public.book_id_seq'" : "pg_get_serial_sequence('"+table+"','id')";
    sql += "DO $$ DECLARE seq regclass := "+sequence+"; BEGIN "+
      "IF (SELECT count(*) FROM "+table+") <> "+data.rows[name].length+" THEN RAISE EXCEPTION 'Row count mismatch'; END IF; "+
      "EXECUTE format('ALTER SEQUENCE %s RESTART WITH %s',seq,(SELECT coalesce(max(id),0)+1 FROM "+table+")); END $$;\n";
  }
  query(db,sql+(apply?'COMMIT;':'ROLLBACK;'));
  return data;
}

module.exports = {query,exportCatalog,importCatalog};
if (require.main === module) {
  const [mode, container, database, user, dir, option] = process.argv.slice(2);
  assert(dir && ['export','import'].includes(mode), 'Expected export|import CONTAINER DATABASE USER DIRECTORY [UPLOAD_ROOT|--apply]');
  const db = {container,database,user};
  if (mode === 'import') {
    assert.equal(database,'oldb_prod');
    assert.equal(user,'oldb_prod');
    assert(!option || option==='--apply');
  }
  const data = mode==='export' ? exportCatalog(db,dir,option) : importCatalog(db,dir,option==='--apply');
  console.log(mode==='export'?'Exported':option?'Committed':'Checked and rolled back',
    Object.fromEntries(names.map(n=>[n,data.rows[n].length])), 'Local media:',Object.keys(data.media).length);
}
