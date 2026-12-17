-- Roles and schemas (least privilege): one login per service owning one schema, plus a read-only reporting login.
-- psql variables: ing, eq, ro = the three passwords.
SELECT format('CREATE ROLE %I LOGIN', r) FROM unnest(ARRAY['ingestion', 'equipment', 'uc34_readonly']) r
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) \gexec
ALTER ROLE ingestion     PASSWORD :'ing';
ALTER ROLE equipment     PASSWORD :'eq';
ALTER ROLE uc34_readonly PASSWORD :'ro' CONNECTION LIMIT 10;
ALTER ROLE uc34_readonly SET default_transaction_read_only = on;
ALTER ROLE uc34_readonly SET statement_timeout = '30s';
CREATE SCHEMA IF NOT EXISTS ingestion AUTHORIZATION ingestion;
CREATE SCHEMA IF NOT EXISTS equipment AUTHORIZATION equipment;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
