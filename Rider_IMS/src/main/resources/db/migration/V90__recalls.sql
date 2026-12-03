-- §5.4/FR-TRC-006 recalls: a first-class object with scope (recall_lots), status, and
-- opened/closed audit stamps. Placing a lot under an open recall sets that lot's recall_id
-- (BR-043), which hard-blocks it from every subsequent movement. Unlike lots/serial_units this
-- aggregate has no shared AuditInfo embeddable -- Recall carries its own plain opened/closed
-- by/at columns instead (see Recall's class comment).
create table recalls (
    id           varchar(36)  not null,
    reason       varchar(500) not null,
    status       varchar(20)  not null,
    opened_by    varchar(100) not null,
    opened_at    datetime(6)  not null,
    closed_by    varchar(100),
    closed_at    datetime(6),
    primary key (id)
) engine=InnoDB;

create table recall_lots (
    recall_id  varchar(36)  not null,
    lot_id     varchar(100) not null
) engine=InnoDB;

alter table recall_lots add constraint fk_recall_lots_recall foreign key (recall_id) references recalls (id);
