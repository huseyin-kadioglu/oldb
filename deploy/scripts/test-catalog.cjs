const {query,exportCatalog,importCatalog} = require('./catalog.cjs');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const docker = (...args) => require('node:child_process').execFileSync('docker',args,{encoding:'utf8'}).trim();
const temp = fs.mkdtempSync(path.join(require('node:os').tmpdir(),'oldb-catalog-'));
const dir = path.join(temp,'transfer');
const container = docker('run','--rm','--network','none','-d','-e','POSTGRES_HOST_AUTH_METHOD=trust','postgres:17');
const source = {container,user:'postgres',database:'source'};
const target = {...source,database:'target'};
try {
  docker('exec',container,'sh','-ec','for i in $(seq 1 60); do pg_isready -h 127.0.0.1 -U postgres && exit 0; sleep 1; done; exit 1');
  query({...source,database:'postgres'},'CREATE DATABASE source; CREATE DATABASE target;');
  const migrations = path.resolve(__dirname,'../../oldb-backend/src/main/resources/db/migration');
  const files = fs.readdirSync(migrations).filter(f=>/^V\d+__.*\.sql$/.test(f)).sort((a,b)=>parseInt(a.slice(1))-parseInt(b.slice(1)));
  for (const db of [source,target]) for (const file of files) query(db,fs.readFileSync(path.join(migrations,file),'utf8'));
  console.log('Schema OK:',files.length);
  query(source,`
    INSERT INTO users(id,contribution_point,status,email,full_name,password,username)
      VALUES(1,0,true,'private@example.org','Private','private','private');
    INSERT INTO comments(like_count,spoiler,created_at,target_id,user_id,target_type,body)
      VALUES(0,false,now(),7,1,'BOOK','private');
    INSERT INTO authors(id,name,won_nobel_prize,portrait) VALUES(2,'Yazar',false,'https://example.org/portrait.jpg');
    INSERT INTO translators(id,name) VALUES(3,'Çevirmen');
    INSERT INTO books(id,author_id,translator_id,publisher_id,title,genres,publication_year,editor_choice,is_won_nobel_prize,new_release,weekly_pick,cover_url,admin_notes,created_by)
      VALUES(7,2,3,19,'İstanbul''da','Öykü',1999,true,false,false,false,'/uploads/covers/test.jpg','private','private');
    INSERT INTO user_activity(rating,book_id,user_id,comment) VALUES(3.5,7,1,'private');
    INSERT INTO book_identifiers(book_id,id_type,id_value) VALUES(7,'ISBN13','9780000000000');
    INSERT INTO bestseller_lists(id,list_type,title,source_name,period_start,period_end) VALUES(4,'WEEKLY','Top','Site',current_date,current_date);
    INSERT INTO bestseller_list_items(list_id,book_id,rank_position) VALUES(4,7,1);
    INSERT INTO editorial_shelves(id,title,updated_by) VALUES(5,'Vitrin','private');
    INSERT INTO editorial_shelf_items(shelf_id,book_id,position) VALUES(5,7,1);
    INSERT INTO book_store_links(book_id,store_code,product_url,price_amount,price_currency) VALUES(7,'KITAPYURDU','https://example.org/product',123.45,'TRY');
  `);
  fs.mkdirSync(path.join(temp,'covers'));
  fs.writeFileSync(path.join(temp,'covers/test.jpg'),'sample');
  fs.mkdirSync(path.join(temp,'avatars'));
  fs.writeFileSync(path.join(temp,'avatars/avatar.jpg'),'private');
  const data=exportCatalog(source,dir,temp);
  assert(!JSON.stringify(data).includes('private'));
  assert(!fs.existsSync(path.join(dir,'uploads/avatars')));
  const manifest = path.join(dir,'catalog.json');
  const changed = structuredClone(data);
  changed.rows.books[0].author_id = '999';
  fs.writeFileSync(manifest,JSON.stringify(changed));
  assert.throws(()=>importCatalog(target,dir,true),/Broken reference/);
  changed.rows.books[0].author_id = '2';
  changed.rows.books[0].created_by = 'private';
  fs.writeFileSync(manifest,JSON.stringify(changed));
  assert.throws(()=>importCatalog(target,dir,true),assert.AssertionError);
  delete changed.rows.books[0].created_by;
  changed.rows.book_store_links[0].store_code = 'INVALID';
  fs.writeFileSync(manifest,JSON.stringify(changed));
  assert.throws(()=>importCatalog(target,dir,true),/chk_store_code/);
  assert.equal(query(target,'SELECT count(*) FROM authors;'),'0');
  fs.writeFileSync(manifest,JSON.stringify(data));
  importCatalog(target,dir);
  assert.equal(query(target,'SELECT count(*) FROM books;'),'0');
  importCatalog(target,dir,true);
  assert.throws(()=>importCatalog(target,dir,true),/Nonempty/);
  assert.equal(query(target,'SELECT (SELECT count(*) FROM users)+(SELECT count(*) FROM user_activity)+(SELECT count(*) FROM comments);'),'0');
  assert.deepEqual(exportCatalog(target,path.join(temp,'roundtrip'),path.join(dir,'uploads')),data);
  assert.equal(query(target,"SELECT nextval('public.book_id_seq');"),'8');
  fs.writeFileSync(path.join(dir,'uploads/covers/test.jpg'),'corrupted');
  assert.throws(()=>importCatalog(target,dir),/Media mismatch/);
  console.log('PASS: 9 tables, privacy, rollback, round trip, duplicate rejection, sequences, media');
} finally {
  docker('stop','-t','3',container);
  fs.rmSync(temp,{recursive:true,force:true});
}
