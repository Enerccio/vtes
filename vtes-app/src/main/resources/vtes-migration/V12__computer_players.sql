-- The computer players with a name (players.ComputerPlayer), and what each remembers of its games with a user (players.PlayerMemory)
CREATE TABLE computer_players
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    userId       bigint,
    name         varchar(60) not null,
    bot          varchar(20) not null,
    ai           varchar(36),
    manner       varchar(400),
    shared       boolean     not null
);

CREATE INDEX computer_players_user ON computer_players (userId);

CREATE TABLE computer_players_SEQ
(
    next_val bigint
);
INSERT INTO computer_players_SEQ (next_val) VALUES (1);

CREATE TABLE player_memories
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    userId       bigint,
    playerId     bigint,
    learning     boolean     not null,
    content      clob,
    unique (playerId, userId)
);

CREATE TABLE player_memories_SEQ
(
    next_val bigint
);
INSERT INTO player_memories_SEQ (next_val) VALUES (1);
