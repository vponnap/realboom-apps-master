-- rider_admin: Admin-owned data moved off MongoDB. One table per former collection; the whole
-- document lives in doc (jsonb) and is read/written by shared.persistence.JsonDocumentStore.
-- Rides, customers and fare configs are NOT here -- they are owned by RideService, CustomerService
-- and PricingService and reached through their internal admin APIs.

CREATE TABLE admin_users (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_admin_users_created_at ON admin_users (created_at);
CREATE UNIQUE INDEX uk_admin_users_email ON admin_users (lower(doc->>'email'));

CREATE TABLE audit_logs (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at);
CREATE INDEX idx_audit_logs_admin ON audit_logs ((doc->>'adminUserId'));
CREATE INDEX idx_audit_logs_request ON audit_logs ((doc->>'requestId'));
CREATE INDEX idx_audit_logs_ts ON audit_logs (((doc->>'timestamp')::numeric));

CREATE TABLE drivers (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_drivers_created_at ON drivers (created_at);
CREATE UNIQUE INDEX uk_drivers_phone ON drivers ((doc->>'phoneNumber'));
CREATE INDEX idx_drivers_status ON drivers ((doc->>'status'));
CREATE INDEX idx_drivers_vendor ON drivers ((doc->>'vendorId'));

CREATE TABLE geo_zones (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_geo_zones_created_at ON geo_zones (created_at);

CREATE TABLE driver_earnings (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_driver_earnings_created_at ON driver_earnings (created_at);
CREATE INDEX idx_driver_earnings_driver ON driver_earnings ((doc->>'driverId'));

CREATE TABLE earnings_disputes (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_earnings_disputes_created_at ON earnings_disputes (created_at);
CREATE INDEX idx_earnings_disputes_status ON earnings_disputes ((doc->>'status'));

CREATE TABLE invoices (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_invoices_created_at ON invoices (created_at);

CREATE TABLE payout_batches (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_payout_batches_created_at ON payout_batches (created_at);

CREATE TABLE payout_items (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_payout_items_created_at ON payout_items (created_at);

CREATE TABLE vendor_earnings (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_vendor_earnings_created_at ON vendor_earnings (created_at);
CREATE INDEX idx_vendor_earnings_vendor ON vendor_earnings ((doc->>'vendorId'));

CREATE TABLE in_app_notifications (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_in_app_notifications_created_at ON in_app_notifications (created_at);
CREATE INDEX idx_in_app_notifications_admin ON in_app_notifications ((doc->>'adminUserId'));

CREATE TABLE notifications (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_created_at ON notifications (created_at);

CREATE TABLE notification_templates (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_notification_templates_created_at ON notification_templates (created_at);

CREATE TABLE payments (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_payments_created_at ON payments (created_at);
CREATE INDEX idx_payments_ride ON payments ((doc->>'rideId'));
CREATE INDEX idx_payments_user ON payments ((doc->>'userId'));
CREATE INDEX idx_payments_order ON payments ((doc->>'razorpayOrderId'));

CREATE TABLE collection_field_metadata (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_collection_field_metadata_created_at ON collection_field_metadata (created_at);

CREATE TABLE refund_requests (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_refund_requests_created_at ON refund_requests (created_at);

CREATE TABLE support_tickets (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_support_tickets_created_at ON support_tickets (created_at);
CREATE INDEX idx_support_tickets_status ON support_tickets ((doc->>'status'));
CREATE INDEX idx_support_tickets_ref ON support_tickets ((doc->>'ticketReference'));

CREATE TABLE surge_history (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_surge_history_created_at ON surge_history (created_at);
CREATE INDEX idx_surge_history_zone ON surge_history ((doc->>'zoneId'));

CREATE TABLE surge_overrides (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_surge_overrides_created_at ON surge_overrides (created_at);
CREATE INDEX idx_surge_overrides_zone ON surge_overrides ((doc->>'zoneId'));

CREATE TABLE driver_vehicle_links (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_driver_vehicle_links_created_at ON driver_vehicle_links (created_at);

CREATE TABLE vehicles (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_vehicles_created_at ON vehicles (created_at);
CREATE UNIQUE INDEX uk_vehicles_number ON vehicles ((doc->>'vehicleNumber'));
CREATE INDEX idx_vehicles_status ON vehicles ((doc->>'status'));
CREATE INDEX idx_vehicles_vendor ON vehicles ((doc->>'vendorId'));

CREATE TABLE vendors (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_vendors_created_at ON vendors (created_at);
CREATE UNIQUE INDEX uk_vendors_email ON vendors (lower(doc->>'email'));
CREATE INDEX idx_vendors_status ON vendors ((doc->>'status'));
