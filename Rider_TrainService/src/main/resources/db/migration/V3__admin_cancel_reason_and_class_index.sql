-- Admin-initiated cancellations record why the admin cancelled (the acting admin id is already kept in
-- created_by / updated_by). Owner-initiated rows leave it null.
ALTER TABLE train_cancellations ADD COLUMN cancel_reason varchar(500);

-- The admin booking list filters by travel class.
CREATE INDEX idx_train_bookings_j_class ON train_bookings (j_class);
