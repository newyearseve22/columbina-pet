# Usage: python offline/vision_db.py <classpath from offline/check.ps1>
import sqlite3, subprocess, sys

def test(name):
 return subprocess.check_output(['java','-Dfile.encoding=UTF-8','-cp',sys.argv[1],'cn.moon.pet.'+name,'dump'],encoding='utf8').splitlines()

from pathlib import Path
import tempfile
result,table,clean,insert,trim,expire,history,photo,off,visible,note=test('ToneCheck')
print(result)
db=sqlite3.connect(':memory:')
db.execute('create table entries(id integer primary key autoincrement,kind text,body text,stamp integer,pin integer,face integer)')
for sql in [table,clean,expire]*2:db.execute(sql)
def add(kind,body='test'):
 return db.execute('insert into entries(kind,body) values(?,?)',(kind,body)).lastrowid
for kind in ['screen','photo']:
 for delete in ['source','reply','age']:
  db.execute('delete from entries')
  src=add(kind)
  add('fact')
  reply=add(kind+'Reply',visible)
  db.execute(insert,(note,reply))
  assert db.execute(history).fetchall()==[('me','test\n〔先前画面资料，仅作背景〕'+note),('her',('[上次截图回复] ' if kind=='screen' else '[上次相册回复] ')+visible)]
  assert not db.execute(off).fetchall()
  add('photo','current')
  assert len(db.execute(photo).fetchall())==2
  if delete=='age':
   for _ in range(15):add('me')
   assert db.execute('select count(*) from plus_image_notes').fetchone()[0]==1
   add('her')
  else:db.execute('delete from entries where id=?',(src if delete=='source' else reply,))
  assert not db.execute('select * from plus_image_notes').fetchall()
print('SQLite PASS: screenshot, album, next turn, disabled, deletion, 18-message expiry')

adult,status=test('IntimacyCheck')
print(status)
db.execute('delete from entries')
add('me','ordinary')
add('her','normal reply')
for i in range(10):
 add('intimate_me',str(i))
 add('intimate_her','answer'+str(i))
add('fact','saved')
for query in (history,off):
 assert db.execute(query).fetchall()==[('me','ordinary'),('her','normal reply')]
assert db.execute(adult).fetchall()==[row for i in range(1,10) for row in [('me',str(i)),('her','answer'+str(i))]]
db.execute("delete from entries where kind!='fact'")
assert not db.execute(adult).fetchall() and db.execute('select body from entries').fetchall()==[('saved',)]
print('SQLite PASS: isolated ordinary/adult histories, 18 messages, clear and preserve facts')

frame,cleanup,save,read,shared=test("VisionCheck")
db.execute(frame)
db.execute(cleanup)
for kind in ["screen","photo"]:
 for reason in ["delete","reply","clear","age"]:
  db.execute("delete from entries")
  src=add(kind,"private caption")
  rid=add(kind+"Reply","private answer")
  db.execute(insert,("summary",rid))
  for slot in [1,2]:db.execute(save,(slot,"boat"+str(slot),rid))
  add("me","ordinary")
  add("intimate_me","question")
  rows=db.execute(read,("intimate_me","intimate_me")).fetchall()
  assert [r[4] for r in rows]==[None,"boat1","boat2"] and [r[2] for r in rows]==["question","",""],rows
  if reason=="age":
   for i in range(15):add("intimate_her","age")
  elif reason=="clear":db.execute("delete from entries")
  else:db.execute("delete from entries where id=?",(src if reason=="delete" else rid,))
  assert not db.execute("select * from plus_frames").fetchall()
print("Independent frames PASS: source/reply deletion, clear, expiry, isolated focus")

db.execute("delete from entries")
for k,tag in [('screen','[上次截图回复] '),('photo','[上次相册回复] ')]:
 for annotated in (False,True):
  for remove in ('src','rid','age'):
   db.execute("delete from entries")
   add('me','excluded user')
   add('her','excluded answer')
   src=add(k,"caption")
   rid=add(k+"Reply","That smile surprised me")
   if annotated: db.execute(insert,("cat",rid))
   add("intimate_me","You too?")
   rows=db.execute(shared).fetchall()
   assert rows==[('me','caption'+('\n〔先前画面资料，仅作背景〕cat' if annotated else '')),('her',tag+'That smile surprised me'),('me','You too?')],rows
   assert db.execute(off).fetchall()==[('me','excluded user'),('her','excluded answer')]
   if remove!='age':
    db.execute("delete from entries where id=?",(src if remove=='src' else rid,))
    assert db.execute(shared).fetchall()==[('me','You too?')]
   else:
    for i in range(15):add("intimate_her","answer")
    assert db.execute(shared).fetchall()[:3]==rows
    add("intimate_me","next")
    assert not any('caption' in s or tag in s for _,s in db.execute(shared))
   assert not db.execute("select * from plus_image_notes").fetchall()
print("Shared image conversation PASS: screenshot/album, caption and assistant role with/without notes, isolated text, deletion, 18/19 boundary")

# Use the actual enum SQL and a new on-disk fixture to simulate upgrade and restart.
create,filterOff,byId,ins,autoIns,readNormal,listNormal,edit,insP,autoP,readP,listP,editP,msg=test("FactCheck")
for typ in ['intimate_photo','intimate_screen']:
 db.execute('DELETE FROM entries')
 src=add(typ,'private question')
 rid=add(typ+'Reply','private answer')
 db.execute(insert,('private note',rid))
 assert 'private note' in str(db.execute(shared).fetchall()) and 'private answer' in str(db.execute(shared).fetchall())
 assert not db.execute(history).fetchall()
 assert not db.execute(read,('me','me')).fetchall()
 assert not db.execute('SELECT e.body FROM entries e WHERE 1 '+filterOff).fetchall()
 db.execute('DELETE FROM entries WHERE id=?',(src,))
 assert not db.execute(shared).fetchall()
print("Private image pairs: both sources isolated from history, normal frames, export; deletion PASS")

print(msg)
with tempfile.TemporaryDirectory(dir='.') as temp:
 filename=Path(temp)/'facts.db'
 db=sqlite3.connect(filename)
 db.execute("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT,kind TEXT,body TEXT,stamp INTEGER,pin INTEGER,face INTEGER)")
 db.execute(ins,("base",1,1))
 db.execute(create)
 db.execute(create)
 for _ in range(2):db.execute(autoP,("extra",2,"extra"))
 assert db.execute(listNormal).fetchall()==[(1,"base",1)]
 assert db.execute(listP).fetchall()==[(1,"extra",0)]
 db.execute(insP,("star",3,0))
 db.execute(editP,("renamed",1,1))
 db.execute(edit,("ordinary",1,1))
 assert db.execute(listP).fetchall()==[(1,"renamed",1),(2,"star",0)]
 db.execute("DELETE FROM intimate_facts WHERE "+byId,(2,))
 db.execute(autoIns,("other",4,"other"))
 for kind in ("me","her","intimate_me","intimate_her"):
  db.execute("INSERT INTO entries(kind,body) VALUES(?,?)",(kind,kind))
 log="SELECT e.kind FROM entries e WHERE e.kind!='fact' "
 assert db.execute(log+filterOff).fetchall()==[("me",),("her",)]
 assert len(db.execute(log).fetchall())==4
 assert db.execute("select body,pin from entries where kind='fact' order by id").fetchall()==[("ordinary",1),("other",0)]
 db.execute("delete from entries where kind!='fact'")
 db.commit()
 db.close()
 db=sqlite3.connect(filename)
 assert db.execute(readNormal).fetchall()==[("ordinary",1),("other",0)]
 assert db.execute(readP).fetchall()==[("renamed",1)]
 db.execute("delete from entries where kind='fact'")
 assert db.execute(readP).fetchall()==[("renamed",1)]
 db.execute(ins,("keep",5,0))
 db.execute("delete from intimate_facts where kind='fact'")
 assert db.execute(readNormal).fetchall()==[("keep",0)]
 db.close()
print("SQLite layered memory PASS: upgrade/restart, isolated IDs, automatic dedup, manual edit, pin, clear, chat and export")
