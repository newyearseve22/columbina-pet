# Usage: python offline/vision_db.py <classpath from offline/check.ps1>
import sqlite3, subprocess, sys

def test(name):
 return subprocess.check_output(['java','-Dfile.encoding=UTF-8','-cp',sys.argv[1],'cn.moon.pet.'+name,'dump'],encoding='utf8').splitlines()

result,table,clean,insert,trim,expire,history,photo,off,visible,note=test('ToneCheck')
print(result)
db=sqlite3.connect(':memory:')
db.execute('create table entries(id integer primary key autoincrement,kind text,body text,stamp integer,pin integer,face integer)')
for sql in [table,clean,expire]*2:db.execute(sql)
def add(kind,body='test'):
 return db.execute('insert into entries(kind,body) values(?,?)',(kind,body)).lastrowid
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
add("screen","no caption leakage")
add("screenReply","no reply leakage")
add("intimate_me","follow up")
assert db.execute(shared).fetchall()==[("me","〔先前画面资料，仅作背景〕曾发送图片，无可靠细节，请勿猜测"),("me","follow up")]
for k in ("screen","photo"):
 db.execute("delete from entries")
 add("me","private")
 src=add(k,"caption")
 rid=add(k+"Reply","ordinary answer")
 db.execute(insert,("formula A",rid))
 add("intimate_me","question")
 rows=db.execute(shared).fetchall()
 assert len(rows)==2 and rows[0][1].endswith("formula A") and rows[1]==("me","question"),rows
 for i in range(15):add("intimate_her","answer")
 assert db.execute("select count(*) from plus_image_notes").fetchone()[0]==1
 add("intimate_me","next")
 assert not db.execute("select * from plus_image_notes").fetchall()
print("Shared notes PASS: both sources, no captions/ordinary answers, 18/19 boundary")
