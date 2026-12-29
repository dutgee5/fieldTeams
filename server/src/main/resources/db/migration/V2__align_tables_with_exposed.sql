
ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS username VARCHAR(64);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'users' AND column_name = 'email'
    ) THEN
UPDATE public.users
SET username = COALESCE(username, email)
WHERE username IS NULL;
END IF;
END $$;

ALTER TABLE public.users
    ALTER COLUMN username SET NOT NULL;

ALTER TABLE public.users
ALTER COLUMN password_hash TYPE VARCHAR(255);

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username ON public.users (username);

ALTER TABLE public.users
DROP COLUMN IF EXISTS email,
    DROP COLUMN IF EXISTS created_at;


ALTER TABLE public.refresh_tokens
    ADD COLUMN IF NOT EXISTS expires_at_epoch_sec BIGINT,
    ADD COLUMN IF NOT EXISTS revoked BOOLEAN NOT NULL DEFAULT FALSE;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'refresh_tokens' AND column_name = 'expires_at'
    ) THEN
UPDATE public.refresh_tokens
SET expires_at_epoch_sec = COALESCE(
        expires_at_epoch_sec,
        EXTRACT(EPOCH FROM expires_at)::BIGINT
                           )
WHERE expires_at_epoch_sec IS NULL;
END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'refresh_tokens' AND column_name = 'revoked_at'
    ) THEN
UPDATE public.refresh_tokens
SET revoked = TRUE
WHERE revoked_at IS NOT NULL;
END IF;
END $$;

ALTER TABLE public.refresh_tokens
    ALTER COLUMN expires_at_epoch_sec SET NOT NULL;

ALTER TABLE public.refresh_tokens
DROP COLUMN IF EXISTS family_id,
    DROP COLUMN IF EXISTS expires_at,
    DROP COLUMN IF EXISTS revoked_at,
    DROP COLUMN IF EXISTS replaced_by_id,
    DROP COLUMN IF EXISTS created_at;

ALTER TABLE public.field_records
    ADD COLUMN IF NOT EXISTS payload TEXT,
    ADD COLUMN IF NOT EXISTS updated_at_epoch_ms BIGINT;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'field_records' AND column_name = 'payload_json'
    ) THEN
UPDATE public.field_records
SET payload = COALESCE(payload, payload_json)
WHERE payload IS NULL;
END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'field_records' AND column_name = 'updated_at'
    ) THEN
UPDATE public.field_records
SET updated_at_epoch_ms = COALESCE(
        updated_at_epoch_ms,
        (EXTRACT(EPOCH FROM updated_at) * 1000)::BIGINT
                          )
WHERE updated_at_epoch_ms IS NULL;
END IF;
END $$;

ALTER TABLE public.field_records
    ALTER COLUMN payload SET NOT NULL,
ALTER COLUMN version TYPE BIGINT USING version::BIGINT,
    ALTER COLUMN updated_at_epoch_ms SET NOT NULL;

ALTER TABLE public.field_records
DROP COLUMN IF EXISTS title,
    DROP COLUMN IF EXISTS payload_json,
    DROP COLUMN IF EXISTS updated_at;

ALTER TABLE public.sync_operations
    ADD COLUMN IF NOT EXISTS status VARCHAR(32),
    ADD COLUMN IF NOT EXISTS created_at_epoch_ms BIGINT;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'sync_operations' AND column_name = 'status_code'
    ) THEN
UPDATE public.sync_operations
SET status = COALESCE(status, status_code::TEXT)
WHERE status IS NULL;
END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'sync_operations' AND column_name = 'created_at'
    ) THEN
UPDATE public.sync_operations
SET created_at_epoch_ms = COALESCE(
        created_at_epoch_ms,
        (EXTRACT(EPOCH FROM created_at) * 1000)::BIGINT
                          )
WHERE created_at_epoch_ms IS NULL;
END IF;
END $$;

ALTER TABLE public.sync_operations
ALTER COLUMN operation_id TYPE VARCHAR(128) USING operation_id::TEXT,
    ALTER COLUMN status SET NOT NULL,
    ALTER COLUMN created_at_epoch_ms SET NOT NULL;

ALTER TABLE public.sync_operations
DROP COLUMN IF EXISTS status_code,
    DROP COLUMN IF EXISTS created_at;
