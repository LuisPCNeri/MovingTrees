CREATE INDEX ix_ledger_municipality_created
    ON ledger_entry (municipality_id, created_at DESC, id DESC);
