-- The collection channel (CASH or UPI) of a direct-collection sale (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D13), kept on the
-- sale posting outbox so a sale the relay books after a Wallet outage reaches the Wallet journal with it, as the caller's own
-- booking does. Null for every other sale and for the rows already queued. Nothing existing is changed.
alter table sale_posting_outbox add column channel varchar(10);
