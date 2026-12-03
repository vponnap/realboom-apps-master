-- §5.6 TRF: additional reason codes for inter-site transfer despatch/receipt postings.
insert into reason_codes (code, description, active) values
    ('TRF-DESPATCH', 'Inter-site transfer despatch (source site to in-transit)', true),
    ('TRF-RECEIPT',  'Inter-site transfer receipt (in-transit to destination site)', true);
