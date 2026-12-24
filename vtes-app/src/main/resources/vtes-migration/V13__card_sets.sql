-- The users' sets of their own cards (cards.CustomSet), and what a card has of its set: which one, where in it, and its rarity there
CREATE TABLE custom_card_sets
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
    abbreviation varchar(20),
    format       varchar(60),
    symbol       varchar(64),
    shared       boolean      not null
);

CREATE INDEX custom_card_sets_user ON custom_card_sets (userId);

CREATE TABLE custom_card_sets_SEQ
(
    next_val bigint
);
INSERT INTO custom_card_sets_SEQ (next_val) VALUES (1);

ALTER TABLE custom_cards ADD COLUMN setId bigint;
ALTER TABLE custom_cards ADD COLUMN position integer;
ALTER TABLE custom_cards ADD COLUMN rarity varchar(20);
-- what still has to be done before the card may be published
ALTER TABLE custom_cards ADD COLUMN unfinished clob;
-- for a card that was imported: its id where it came from, what it was made of, and its draft as the import left it
ALTER TABLE custom_cards ADD COLUMN source varchar(64);
ALTER TABLE custom_cards ADD COLUMN sourceHash varchar(64);
ALTER TABLE custom_cards ADD COLUMN sourceState varchar(64);

CREATE INDEX custom_cards_set ON custom_cards (setId);

-- what the picture of a version shows of its set, as it was when it was published
ALTER TABLE custom_card_versions ADD COLUMN printed clob;
