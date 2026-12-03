-- Ratings of customers given by their drivers (POST /api/v1/customer/rides/{rideId}/customer-rating).
-- One rating per ride (ride ids are unique platform-wide); tenant_id is the driver's session organization.
CREATE TABLE IF NOT EXISTS customer_rating_by_driver (
    id          VARCHAR(255) PRIMARY KEY,
    tenant_id   VARCHAR(255),
    ride_id     VARCHAR(255) NOT NULL,
    customer_id VARCHAR(255) NOT NULL,
    driver_id   VARCHAR(255) NOT NULL,
    rating      INTEGER      NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment     VARCHAR(500),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ux_customer_rating_by_driver_ride UNIQUE (ride_id)
);
CREATE INDEX IF NOT EXISTS idx_customer_rating_by_driver_tenant_customer
    ON customer_rating_by_driver (tenant_id, customer_id);
