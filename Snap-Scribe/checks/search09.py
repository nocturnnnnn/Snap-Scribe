"""Synthetic host SQLite smoke/benchmark. No phone database is opened."""
from pathlib import Path
import re, sqlite3, statistics, time
db = sqlite3.connect(':memory:')
db.executescript("""
CREATE TABLE snaps(id TEXT PRIMARY KEY, title TEXT, summary TEXT, merchantOrTag TEXT, fullTextSearchable TEXT, amountRupiah INTEGER, verified INTEGER, capturedAtEpochMs INTEGER);
CREATE VIRTUAL TABLE snaps_fts USING fts4(title,summary,merchantOrTag,fullTextSearchable,content=snaps);
CREATE TRIGGER refresh_tokens BEFORE UPDATE ON snaps BEGIN DELETE FROM snaps_fts WHERE docid=old.rowid; END;
CREATE TRIGGER refresh_after AFTER UPDATE ON snaps BEGIN INSERT INTO snaps_fts(docid,title,summary,merchantOrTag,fullTextSearchable) VALUES(new.rowid,new.title,new.summary,new.merchantOrTag,new.fullTextSearchable); END;
""")
db.executemany("INSERT INTO snaps VALUES (?,?,?,?,?,?,?,?)",
 ((str(i),'Shop','Bill','Shop',f'Resi JNE{i:08d} total Rp {10000+i}',10000+i,1,i) for i in range(10000)))
db.execute("INSERT INTO snaps_fts(snaps_fts) VALUES ('rebuild')")
base=Path('app/src/main/java/com/genius/snapscribe/data/local/db')
for sql in re.findall(r'db.execSQL\("(.*?)"\)',(base/'SnapScribeDatabase.kt').read_text()):
    db.execute(sql)
assert db.execute('select count(*),sum(verified),sum(favorite) from snaps').fetchone()==(10000,0,0)
queries=[("SELECT * FROM snaps WHERE amountRupiah = ?",(14231,)),
         ("SELECT snaps.* FROM snaps JOIN snaps_fts ON snaps.rowid=snaps_fts.rowid WHERE snaps_fts MATCH ? ORDER BY capturedAtEpochMs DESC",('"JNE00004231"',))]
for sql,args in queries:
    plan=' '.join(x[3] for x in db.execute("EXPLAIN QUERY PLAN "+sql,args))
    assert "INDEX" in plan and "SCAN snaps " not in plan, plan
    samples=[]
    for _ in range(200):
        start=time.perf_counter_ns()
        assert [r[0] for r in db.execute(sql,args)]==['4231']
        samples.append((time.perf_counter_ns()-start)/1000)
    print(sql[:25],plan,'median us',round(statistics.median(samples),2),'p95 us',round(sorted(samples)[189],2))
db.execute("UPDATE snaps SET fullTextSearchable='JNE12345678 revised' WHERE id='4231'")
assert not db.execute(*queries[1]).fetchall()
assert db.execute(queries[1][0],('"JNE12345678"',)).fetchone()[0]=='4231'
print('SQLite',sqlite3.sqlite_version,'migration and correction OK')
