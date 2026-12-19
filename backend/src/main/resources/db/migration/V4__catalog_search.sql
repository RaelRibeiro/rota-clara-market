CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX IF NOT EXISTS product_search_trgm ON product
USING gin ((lower(name || ' ' || category || ' ' || description)) gin_trgm_ops);
