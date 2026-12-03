-- IRCTC reason index a TDR was filed with, so the admin TDR list can show it.
ALTER TABLE train_cancellations ADD COLUMN tdr_reason_index varchar(10);
