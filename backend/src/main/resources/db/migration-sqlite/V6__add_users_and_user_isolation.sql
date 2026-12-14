CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(180) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'USER',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE portfolios ADD COLUMN owner_user_id INTEGER REFERENCES users(id);
ALTER TABLE cash_flow_entries ADD COLUMN user_id INTEGER REFERENCES users(id);
ALTER TABLE dividends_history ADD COLUMN user_id INTEGER REFERENCES users(id);

CREATE INDEX IF NOT EXISTS idx_portfolios_owner_user ON portfolios(owner_user_id);
CREATE INDEX IF NOT EXISTS idx_cash_flow_user_comp ON cash_flow_entries(user_id, competence);
CREATE INDEX IF NOT EXISTS idx_dividends_user_comp ON dividends_history(user_id, competence);
