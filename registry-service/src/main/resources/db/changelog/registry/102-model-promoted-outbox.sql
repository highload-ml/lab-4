--liquibase formatted sql

--changeset registry:102
CREATE TABLE model_promoted_outbox (
    event_id UUID PRIMARY KEY,
    project_id UUID NOT NULL,
    recipient_id UUID NOT NULL,
    model_version_id UUID NOT NULL UNIQUE,
    occurred_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX model_promoted_outbox_pending_idx ON model_promoted_outbox (occurred_at, event_id)
    WHERE published_at IS NULL;
