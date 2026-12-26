"""Exercise the Android legacy history SQL with an in-memory SQLite database."""
import sqlite3, pathlib, re
source=pathlib.Path("app/src/main/java/dev/arkcon/llm/Ark.kt").read_text()
def sql(prefix):
    return next(x for x in re.findall(r'"([^"\n]+)"',source) if x.startswith(prefix))
db=sqlite3.connect(":memory:")
db.execute(sql("CREATE TABLE turns"))
db.execute("INSERT INTO turns(q,a) VALUES('previous','answer')")
db.execute(sql("ALTER TABLE turns"))
db.execute(sql("ALTER TABLE turns ADD COLUMN personality"))
db.execute(sql("ALTER TABLE turns ADD COLUMN updated_at"))
index=sql("CREATE INDEX IF NOT EXISTS turns_thread_id")
db.execute(index)
db.execute(index)
plan=db.execute("EXPLAIN QUERY PLAN "+sql("SELECT q,a,personality FROM turns"),("legacy",)).fetchall()
assert any("turns_thread_id" in row[-1] for row in plan), plan
assert not any("TEMP B-TREE" in row[-1] for row in plan), plan
def recent(key): return [row[:2] for row in db.execute(sql("SELECT q,a,personality FROM turns"),(key,)).fetchall()[::-1]]
assert recent('legacy')==[('previous','answer')]
assert not recent('new')
for n in range(65):
    db.execute(sql("INSERT INTO turns"),('new',str(n),'മലയാളം','ONE.',0))
assert recent('legacy')==[('previous','answer')]
assert recent('new')==[(str(n),'മലയാളം') for n in range(5,65)]
assert db.execute(sql('SELECT thread,q')).fetchall()==[('new','0'),('legacy','previous')]
print('SQLite migration, isolation, ordering and 60-turn limit passed')
predicate=sql("id=(SELECT MAX(id)")
cur=db.execute("UPDATE turns SET a=? WHERE "+predicate,("extended","legacy","previous","answer"))
assert cur.rowcount==1 and recent("legacy")==[("previous","extended")]
assert recent("new")[-1]==("64","മലയാളം")
print("Continue updates only the selected thread")

# v3 previews use the original question and latest response, newest active chat first.
preview_sql=sql("SELECT original.thread")
rows=db.execute(preview_sql).fetchall()
assert rows==[('new','0','64','മലയാളം',0),('legacy','previous','previous','extended',0)]
db.execute(sql("INSERT INTO turns"),('legacy','New follow-up','updated reply','ONE.',0))
assert db.execute(preview_sql).fetchall()[0]==('legacy','previous','New follow-up','updated reply',0)
print("V3 history previews preserve first title and latest answer in activity order")


