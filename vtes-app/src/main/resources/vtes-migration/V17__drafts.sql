-- The users' drafts (drafts.StoredDraft): what was opened and who sits where, and all picks and decks so far. Their games are tournaments
CREATE TABLE drafts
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
    state        varchar(20)  not null,
    ended        timestamp,
    sheet        clob         not null,
    progress     clob         not null
);

CREATE INDEX drafts_user ON drafts (userId);

CREATE TABLE drafts_SEQ
(
    next_val bigint
);
INSERT INTO drafts_SEQ (next_val) VALUES (1);
