-- Geo zones drawn in the admin console's Fare Engine (a polygon on the map with its own fare
-- overrides). Owned by the Pricing service, next to the fare configs they adjust.
-- polygon_coordinates is a JSON array of [lat, lng] pairs, e.g. [[17.38,78.48],[17.40,78.50],[17.37,78.52]].
CREATE TABLE geo_zones (
    id                   VARCHAR(255) PRIMARY KEY,
    name                 VARCHAR(255) NOT NULL,
    city                 VARCHAR(255),
    polygon_coordinates  TEXT NOT NULL,
    base_fare_override   DOUBLE PRECISION NOT NULL DEFAULT 0,
    per_km_override      DOUBLE PRECISION,
    active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMP NOT NULL,
    updated_at           TIMESTAMP NOT NULL
);
CREATE INDEX idx_geo_zones_created_at ON geo_zones(created_at DESC);
