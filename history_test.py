"""SQLite migration transaction and cleanup checks using the production schema.
Kotlin VaultCoreTest exercises the actual encryption and migration helpers.
These host checks do not substitute for Android Keystore / SQLiteOpenHelper tests.
"""
import pathlib, sqlite3, tempfile, os, re

source = pathlib.Path("app/src/main/java/dev/arkcon/llm/Vault.kt").read_text()
def sql(prefix):
    return next(x for x in re.findall(r'"([^"\n]+)"', source) if x.startswith(prefix))

create_vault = sql("CREATE TABLE vault(")
create_cleanup = sql("CREATE TABLE vault_cleanup(")
drop_turns = sql("DROP TABLE turns")
insert_payload = sql("INSERT INTO vault VALUES")
insert_marker = sql("INSERT INTO vault_cleanup(id)")
marker = b"ARK-V1-PLAINTEXT-UNIQUE-e913"

with tempfile.TemporaryDirectory() as tmp:
    path = pathlib.Path(tmp) / "chat.db"
    db = sqlite3.connect(path)
    db.execute("PRAGMA journal_mode=DELETE")
    db.execute("CREATE TABLE turns(id INTEGER PRIMARY KEY,q TEXT,a TEXT,thread TEXT NOT NULL DEFAULT 'legacy',personality TEXT NOT NULL DEFAULT '',updated_at INTEGER NOT NULL DEFAULT 0)")
    original = [
        (1, marker.decode(), "answer", "t1", "ONE.", 100),
        (2, "second", "reply", "t2", "Mira", 200),
        (3, "third", "reply", "t1", "ONE.", 300)
    ]
    db.executemany("INSERT INTO turns VALUES(?,?,?,?,?,?)", original)
    db.execute("PRAGMA user_version=1")
    db.commit()
    assert marker in path.read_bytes()
    db.execute("PRAGMA secure_delete=ON")
    def stage():
        db.execute(create_vault)
        db.execute(create_cleanup)
        # Ciphertext fixture; production AES-GCM itself is tested by VaultCoreTest.
        cipher = os.urandom(2048)
        db.execute(insert_payload, (0, cipher))
        assert db.execute("SELECT payload FROM vault").fetchone()[0] == cipher
        assert db.execute("SELECT * FROM turns ORDER BY id").fetchall() == original
        db.execute(drop_turns)
        db.execute(insert_marker)
        db.execute("PRAGMA user_version=2")
    db.execute("BEGIN")
    stage()
    # Simulated interruption after source DROP but before transaction commit.
    db.rollback()
    assert db.execute("PRAGMA user_version").fetchone() == (1,)
    assert db.execute("SELECT * FROM turns ORDER BY id").fetchall() == original
    assert not db.execute("SELECT name FROM sqlite_master WHERE name='vault'").fetchone()
    db.execute("BEGIN")
    stage()
    db.commit()
    assert db.execute("PRAGMA user_version").fetchone() == (2,)
    assert not db.execute("SELECT name FROM sqlite_master WHERE name='turns'").fetchone()
    assert db.execute("SELECT id FROM vault_cleanup").fetchone() == (1,)
    # Simulate process restart between the committed migration and cleanup.
    db.close()
    db=sqlite3.connect(path)
    assert db.execute("SELECT id FROM vault_cleanup").fetchone() == (1,)
    original_cipher = db.execute("SELECT payload FROM vault").fetchone()[0]
    db.execute("VACUUM")
    assert db.execute("SELECT payload FROM vault").fetchone()[0] == original_cipher
    db.execute("DELETE FROM vault_cleanup WHERE id=1")
    db.commit()
    db.close()
    for file in pathlib.Path(tmp).glob("chat.db*"):
        assert marker not in file.read_bytes(), file
    print("SQLite: migration rollback after DROP, committed-version recovery, cleanup marker and plaintext removal passed")
