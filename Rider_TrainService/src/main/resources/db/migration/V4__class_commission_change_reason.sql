-- Why an admin last changed a class commission (the acting admin id is already in updated_by).
ALTER TABLE train_class_commissions ADD COLUMN last_change_reason varchar(200);
