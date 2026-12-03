-- Perceptual hashes of profile photos, to warn when the same picture is on two profiles. The hash is split into four 16-bit bands so
-- near-identical pictures are found by an indexed lookup on any band. Additive only; photos uploaded before this are not hashed.
CREATE TABLE photo_hashes (
  id varchar(255) NOT NULL,
  tenant_id varchar(64) NOT NULL,
  profile_id varchar(255) NOT NULL,
  photo_id varchar(255) NOT NULL,
  hash bigint NOT NULL,
  band0 int NOT NULL,
  band1 int NOT NULL,
  band2 int NOT NULL,
  band3 int NOT NULL,
  created_at timestamptz NOT NULL,
  PRIMARY KEY (id)
);
CREATE UNIQUE INDEX ux_photo_hashes_photo ON photo_hashes (photo_id);
CREATE INDEX ix_photo_hashes_b0 ON photo_hashes (tenant_id, band0);
CREATE INDEX ix_photo_hashes_b1 ON photo_hashes (tenant_id, band1);
CREATE INDEX ix_photo_hashes_b2 ON photo_hashes (tenant_id, band2);
CREATE INDEX ix_photo_hashes_b3 ON photo_hashes (tenant_id, band3);
CREATE INDEX ix_photo_hashes_profile ON photo_hashes (profile_id);
