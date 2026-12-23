-- The platform's cleanup takes the rows it purges off each other first: the deck of a version can be null (decks.StoredDeckVersion)
CREATE TABLE deck_versions_new
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    deckId       bigint,
    number       integer     not null,
    label        varchar(255),
    crypt        clob,
    library      clob,
    missing      clob,
    unique (deckId, number)
);

INSERT INTO deck_versions_new (id, creation, is_deleted, modification, uuid, deckId, number, label, crypt, library, missing)
SELECT id, creation, is_deleted, modification, uuid, deckId, number, label, crypt, library, missing
FROM deck_versions;

DROP TABLE deck_versions;

ALTER TABLE deck_versions_new RENAME TO deck_versions;
