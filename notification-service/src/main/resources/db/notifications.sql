--liquibase formatted sql

--changeset notifications:001
CREATE TABLE notifications (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(32) NOT NULL,
    project_id UUID NOT NULL,
    recipient_id UUID NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    message TEXT NOT NULL
);
CREATE INDEX notifications_recipient_order_idx
    ON notifications (recipient_id, occurred_at DESC, event_id DESC);
