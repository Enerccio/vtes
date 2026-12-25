-- The users' tournaments (tournaments.StoredTournament): who plays with which cards, and how far it is. Their games are files (replay.SavedGames)
CREATE TABLE tournaments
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
    shared       boolean      not null,
    state        varchar(20)  not null,
    ended        timestamp,
    sheet        clob         not null,
    progress     clob         not null
);

CREATE INDEX tournaments_user ON tournaments (userId);

CREATE TABLE tournaments_SEQ
(
    next_val bigint
);
INSERT INTO tournaments_SEQ (next_val) VALUES (1);
