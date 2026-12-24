-- The users' own cards (cards.CustomCard), their published versions, and every number a card ever had
CREATE TABLE custom_cards
(
    id           bigint       not null
        primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null
        unique,
    userId       bigint,
    number       integer      not null
        unique,
    name         varchar(255) not null,
    crypt        boolean      not null,
    shared       boolean      not null,
    draft        clob,
    draftLook    clob,
    draftArt     varchar(64),
    notes        clob,
    copiedFrom   integer
);

CREATE INDEX custom_cards_user ON custom_cards (userId);

CREATE TABLE custom_cards_SEQ
(
    next_val bigint
);
INSERT INTO custom_cards_SEQ (next_val) VALUES (1);

CREATE TABLE custom_card_versions
(
    id           bigint       not null
        primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null
        unique,
    cardId       bigint,
    number       integer      not null,
    name         varchar(255) not null,
    script       clob,
    hash         varchar(64)  not null,
    look         clob,
    art          varchar(64),
    label        varchar(255),
    unique (cardId, number)
);

CREATE TABLE custom_card_versions_SEQ
(
    next_val bigint
);
INSERT INTO custom_card_versions_SEQ (next_val) VALUES (1);

-- a row stays when its card is purged, so that the number is never given again and decks can still name the card
CREATE TABLE custom_card_numbers
(
    id           bigint       not null
        primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null
        unique,
    number       integer      not null
        unique,
    name         varchar(255) not null,
    crypt        boolean      not null,
    madeBy       bigint,
    seen         boolean      not null
);

CREATE TABLE custom_card_numbers_SEQ
(
    next_val bigint
);
INSERT INTO custom_card_numbers_SEQ (next_val) VALUES (1);
