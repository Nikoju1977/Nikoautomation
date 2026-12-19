"""Local episodic memory; stores observed outcomes separately from predictions."""
import json
import sqlite3
from contextlib import closing

class Memory:
    def __init__(self, path):
        self.path = path
        with closing(sqlite3.connect(path)) as db, db:
            db.execute("""CREATE TABLE IF NOT EXISTS episodes (
                id INTEGER PRIMARY KEY,
                observation TEXT NOT NULL,
                action TEXT NOT NULL,
                prediction TEXT NOT NULL,
                outcome TEXT,
                created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
            )""")

    def record(self, observation, action, prediction):
        with closing(sqlite3.connect(self.path)) as db, db:
            cursor = db.execute(
                "INSERT INTO episodes(observation, action, prediction) VALUES (?, ?, ?)",
                (json.dumps(observation, allow_nan=False), action,
                 json.dumps(prediction, allow_nan=False)))
            return cursor.lastrowid

    def observe_outcome(self, episode_id, outcome):
        with closing(sqlite3.connect(self.path)) as db, db:
            cursor = db.execute(
                "UPDATE episodes SET outcome=? WHERE id=? AND outcome IS NULL",
                (json.dumps(outcome, allow_nan=False), episode_id))
            if cursor.rowcount != 1:
                raise ValueError("Unknown or already completed episode")

    def recent(self, limit=20):
        if not isinstance(limit, int) or not 1 <= limit <= 1000:
            raise ValueError("Invalid limit")
        with closing(sqlite3.connect(self.path)) as db:
            rows = db.execute(
                "SELECT id, observation, action, prediction, outcome FROM episodes ORDER BY id DESC LIMIT ?",
                (limit,)).fetchall()
        return [{"id": i, "observation": json.loads(o), "action": a,
                 "prediction": json.loads(p), "outcome": json.loads(r) if r is not None else None}
                for i, o, a, p, r in rows]
