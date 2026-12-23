-- The users' decks (decks.StoredDeck) and their cards at every save (decks.StoredDeckVersion)
CREATE TABLE decks
(
    id           bigint       not null
        primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null
        unique,
    userId       bigint,
    name         varchar(255) not null,
    author       varchar(255),
    description  clob,
    tags         varchar(255),
    shared       boolean      not null,
    plan         clob
);

CREATE INDEX decks_user ON decks (userId);

CREATE TABLE deck_versions
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    deckId       bigint      not null,
    number       integer     not null,
    label        varchar(255),
    crypt        clob,
    library      clob,
    missing      clob,
    unique (deckId, number)
);

CREATE TABLE decks_SEQ
(
    next_val bigint
);
INSERT INTO decks_SEQ (next_val) VALUES (1);

CREATE TABLE deck_versions_SEQ
(
    next_val bigint
);
INSERT INTO deck_versions_SEQ (next_val) VALUES (1);
