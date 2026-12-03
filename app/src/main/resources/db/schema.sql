CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    full_name TEXT NOT NULL,
    email TEXT NOT NULL,
    phone_number TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS scrolls (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    scroll_key TEXT NOT NULL,
    name TEXT NOT NULL,
    file_path TEXT NOT NULL,
    uploader_id INTEGER NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    uploaded_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
    is_deleted INTEGER NOT NULL DEFAULT 0 CHECK (is_deleted IN (0, 1))
);

CREATE TABLE IF NOT EXISTS downloads (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    scroll_id INTEGER NOT NULL REFERENCES scrolls(id) ON DELETE RESTRICT,
    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    downloaded_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS favourites (
    user_id INTEGER NOT NULL,
    scroll_id INTEGER NOT NULL,
    PRIMARY KEY (user_id, scroll_id),
    FOREIGN KEY (user_id) REFERENCES users(id),
    FOREIGN KEY (scroll_id) REFERENCES scrolls(id)
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_scrolls_key_active ON scrolls(scroll_key) WHERE is_deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS idx_scrolls_name_active ON scrolls(name COLLATE NOCASE) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_scrolls_uploader_id ON scrolls(uploader_id);
CREATE INDEX IF NOT EXISTS idx_downloads_scroll_id ON downloads(scroll_id);
CREATE INDEX IF NOT EXISTS idx_downloads_user_id ON downloads(user_id);
