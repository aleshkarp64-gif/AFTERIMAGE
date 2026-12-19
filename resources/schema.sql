CREATE TABLE IF NOT EXISTS settings (
    name TEXT PRIMARY KEY,
    value INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS progress (
    arena TEXT PRIMARY KEY,
    state BLOB,
    played INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS runs (
    id INTEGER PRIMARY KEY,
    arena TEXT NOT NULL DEFAULT 'CLASSIC',
    score INTEGER NOT NULL,
    ticks INTEGER NOT NULL,
    wave INTEGER NOT NULL,
    gems INTEGER NOT NULL,
    catches INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS by_score ON runs(score DESC,ticks DESC);
CREATE INDEX IF NOT EXISTS by_arena_score ON runs(arena,score DESC,ticks DESC);
