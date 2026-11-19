--liquibase formatted sql

--changeset tracking:204-artifact-file
ALTER TABLE artifacts ADD COLUMN file_id UUID;
ALTER TABLE artifacts ALTER COLUMN path DROP NOT NULL;
ALTER TABLE artifacts ADD CONSTRAINT artifact_has_one_source
    CHECK ((path IS NULL) <> (file_id IS NULL));

--changeset tracking:204-run-outbox
CREATE TABLE run_outbox (
    event_id UUID PRIMARY KEY,
    project_id UUID NOT NULL,
    recipient_id UUID NOT NULL,
    run_id UUID NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL CHECK (status IN ('COMPLETED', 'FAILED')),
    occurred_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX run_outbox_pending_idx ON run_outbox (occurred_at, event_id)
    WHERE published_at IS NULL;
