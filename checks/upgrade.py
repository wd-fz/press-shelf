"""Seed or inspect a disposable CI copy of the database made by the tagged APK."""
import json
import sqlite3
import sys

mode, path = sys.argv[1:]
citation = {"title": "Archive reading", "publisher": "Sample", "author": "Jo",
            "url": "https://example.org/reading", "rights": "Test attribution"}
saved = {"citation": citation, "notes": {"vocabulary": "Bilingual 双语"}}
draft = {"id": "ci-upgrade", "title": "Upgrade check", "reading": "First line.\n第二行。",
         "notes": {"questions": "Why?", "introduction": "A note"}, "sources": [saved]}
with sqlite3.connect(path) as db:
    version = db.execute("pragma user_version").fetchone()[0]
    if mode == "seed":
        assert version == 1
        db.execute("insert into saved values(?,?,?)", (citation["url"], json.dumps(saved), 123))
        db.execute("insert into drafts values(?,?,?,?,?)",
                   (draft["id"], draft["title"], 456, 1, json.dumps(draft)))
    elif mode == "enable-refresh":
        assert version == 2
        # A previous installation could have saved this option before crashing.
        prefs = {"online": True, "background": True, "interval": 6}
        db.execute("insert or replace into preferences(name,data) values('reading',?)", (json.dumps(prefs),))
    elif mode == "verify":
        assert version == 2
        assert db.execute("select count(*) from sources where enabled=1").fetchone()[0] == 0
        assert json.loads(db.execute("select data from saved").fetchone()[0]) == saved
        assert json.loads(db.execute("select data from drafts").fetchone()[0]) == draft
        doc = json.loads(db.execute("select data from documents").fetchone()[0])
        assert doc["revision"] == doc["content"]["original"]
        assert doc["revision"]["title"] == draft["title"]
        text = "\n".join(b["text"] for b in doc["revision"]["blocks"])
        for phrase in [*citation.values(), draft["reading"], "Why?", "A note", "Bilingual 双语"]:
            assert phrase in text, phrase
        print("v1.2.0 in-place upgrade retained text, credit, notes, bookmark and opt-outs.")
    else:
        raise ValueError(mode)
