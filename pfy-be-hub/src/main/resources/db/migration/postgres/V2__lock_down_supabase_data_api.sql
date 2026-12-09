-- Supabase's "Data API" (PostgREST/GraphQL, public anon key) can expose tables over HTTP. This backend is the ONLY
-- intended client (it connects straight to Postgres), so make sure that door stays shut for our schema:
--   * our tables live in their own schema (not "public", which Supabase exposes by default),
--   * Row Level Security is ON with no policies  => API roles can read/write nothing even if the schema is exposed later,
--   * all privileges are revoked from the API roles.
-- The backend's own role (the table owner) is unaffected by RLS.
ALTER TABLE users                 ENABLE ROW LEVEL SECURITY;
ALTER TABLE products              ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders                ENABLE ROW LEVEL SECURITY;
ALTER TABLE order_items           ENABLE ROW LEVEL SECURITY;
ALTER TABLE reviews               ENABLE ROW LEVEL SECURITY;

DO $$
DECLARE r text;
BEGIN
  FOREACH r IN ARRAY ARRAY['anon', 'authenticated'] LOOP
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
      EXECUTE format('REVOKE ALL ON SCHEMA %I FROM %I', current_schema(), r);
      EXECUTE format('REVOKE ALL ON ALL TABLES    IN SCHEMA %I FROM %I', current_schema(), r);
      EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA %I FROM %I', current_schema(), r);
    END IF;
  END LOOP;
END $$;
