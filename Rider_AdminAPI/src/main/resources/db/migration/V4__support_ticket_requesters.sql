-- Customer and driver help desk (/api/v1/helpdesk/tickets): tickets now carry tenantId, requesterId, requesterType,
-- category, lastMessageAt, unread flags and, for tickets copied from Rider_CustomerService, legacyId (all inside doc).
-- Same indexes as the Mongo annotations on SupportTicket, so both persistence modes filter and sort the same way.
-- Equality filters are jsonb containment (doc @> ...), served by the GIN index; ordering is on doc -> 'createdAt'.

CREATE INDEX IF NOT EXISTS idx_support_tickets_doc ON support_tickets USING gin (doc jsonb_path_ops);
CREATE INDEX IF NOT EXISTS idx_support_tickets_requester
    ON support_tickets ((doc ->> 'tenantId'), (doc ->> 'requesterId'), (doc -> 'createdAt') DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_tenant_status
    ON support_tickets ((doc ->> 'tenantId'), (doc ->> 'status'), (doc -> 'createdAt') DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_doc_created ON support_tickets ((doc -> 'createdAt') DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_support_tickets_legacy_id
    ON support_tickets ((doc ->> 'legacyId')) WHERE (doc ->> 'legacyId') IS NOT NULL;
