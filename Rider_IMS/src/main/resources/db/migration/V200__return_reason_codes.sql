-- §5.9 RTN: reason code for the return-receipt posting (customer -> holding location, quarantined).
insert into reason_codes (code, description, active) values
    ('RTN-RECEIPT', 'Customer return received to a holding/quarantine location', true);
