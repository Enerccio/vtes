-- The users' conversations with the assistant about a deck, and the full reviews of its versions (assistant.StoredTalk)
CREATE TABLE deck_talks
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    userId       bigint,
    deckId       bigint,
    bundled      varchar(255),
    kind         varchar(20) not null,
    version      integer     not null,
    cards        varchar(64),
    model        varchar(255),
    report       clob,
    content      clob
);

CREATE INDEX deck_talks_deck ON deck_talks (deckId);
CREATE INDEX deck_talks_user ON deck_talks (userId);

CREATE TABLE deck_talks_SEQ
(
    next_val bigint
);
INSERT INTO deck_talks_SEQ (next_val) VALUES (1);
