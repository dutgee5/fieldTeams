ALTER TABLE field_records
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED',
    ADD COLUMN IF NOT EXISTS priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN IF NOT EXISTS team_id VARCHAR(64) NOT NULL DEFAULT 'team-1',
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS updated_seq BIGSERIAL;

CREATE TABLE IF NOT EXISTS task_notes (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL REFERENCES field_records(id) ON DELETE CASCADE,
    body TEXT NOT NULL,
    created_at_epoch_ms BIGINT NOT NULL,
    change_seq BIGSERIAL
    );

ALTER TABLE sync_operations
    ADD COLUMN IF NOT EXISTS device_id VARCHAR(128),
    ADD COLUMN IF NOT EXISTS result_status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS reason TEXT,
    ADD COLUMN IF NOT EXISTS task_snapshot_json TEXT,
    ADD COLUMN IF NOT EXISTS processed_at_epoch_ms BIGINT;

CREATE UNIQUE INDEX IF NOT EXISTS uq_sync_operations_operation_id
    ON sync_operations (operation_id);

CREATE INDEX IF NOT EXISTS idx_field_records_updated_seq
    ON field_records (updated_seq);

CREATE INDEX IF NOT EXISTS idx_task_notes_change_seq
    ON task_notes (change_seq);
