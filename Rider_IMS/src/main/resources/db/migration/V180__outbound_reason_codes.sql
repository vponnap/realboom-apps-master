-- §5.5 OUT: reason code for the despatch-issue posting (posted at trailer close, FR-OUT-013).
insert into reason_codes (code, description, active) values
    ('OUT-DESPATCH', 'Outbound shipment despatch (customer issue)', true);
