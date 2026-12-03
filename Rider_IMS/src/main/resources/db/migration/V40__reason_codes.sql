-- §4.6 reference data: reason codes. Always relational regardless of railcab.ims.persistence.type
-- (see ReasonCode's class comment) -- Flyway-seeded, not user-managed in this phase.
create table reason_codes (
    code        varchar(30)  not null,
    description varchar(200) not null,
    active      bit          not null,
    primary key (code)
) engine=InnoDB;

insert into reason_codes (code, description, active) values
    ('PO-RCPT',      'Purchase order receipt', true),
    ('BLIND-RCPT',   'Blind receipt, no PO/ASN reference', true),
    ('ADJ-CYCLE-COUNT', 'Adjustment posted from an approved cycle count variance', true),
    ('ADJ-DAMAGE',   'Adjustment for damaged stock', true),
    ('ADJ-SCRAP',    'Adjustment scrapping stock', true),
    ('ADJ-MANUAL',   'Manual stock adjustment', true),
    ('ADJ-REVERSAL', 'System-generated reversal of a prior posting', true);
