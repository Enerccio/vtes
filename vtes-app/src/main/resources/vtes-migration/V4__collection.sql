-- The cards a user owns (decks.StoredCollection), one row for a user, and which decks are built with them
CREATE TABLE collections
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    userId       bigint      unique,
    crypt        clob,
    library      clob,
    missing      clob
);

CREATE TABLE collections_SEQ
(
    next_val bigint
);
INSERT INTO collections_SEQ (next_val) VALUES (1);

ALTER TABLE decks ADD COLUMN built boolean not null default false;
