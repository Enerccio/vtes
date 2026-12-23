-- What the trials of the decks found (trials.StoredTrial): of a version of a user's deck, or of a bundled one by its name
CREATE TABLE deck_trials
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
    version      integer     not null,
    against      integer,
    cards        varchar(64) not null,
    field        varchar(255) not null,
    bot          varchar(20) not null,
    games        integer     not null,
    seed         bigint      not null,
    state        varchar(20) not null,
    report       clob
);

CREATE INDEX deck_trials_deck ON deck_trials (deckId);
CREATE INDEX deck_trials_user ON deck_trials (userId);

CREATE TABLE deck_trials_SEQ
(
    next_val bigint
);
INSERT INTO deck_trials_SEQ (next_val) VALUES (1);
