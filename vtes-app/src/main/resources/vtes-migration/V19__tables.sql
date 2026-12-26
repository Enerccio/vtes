-- Tables of several people (tables.StoredTable): who sits where with which deck, and who sits or sat there, its host among them. The game lies beside the saved ones
CREATE TABLE game_tables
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
    result       varchar(255),
    token        varchar(64),
    sheet        clob         not null,
    reserves     clob         not null
);

CREATE INDEX game_tables_user ON game_tables (userId);

CREATE UNIQUE INDEX game_tables_token ON game_tables (token);

CREATE TABLE game_tables_SEQ
(
    next_val bigint
);
INSERT INTO game_tables_SEQ (next_val) VALUES (1);

CREATE TABLE table_people
(
    tableId bigint not null,
    userId  bigint not null,
    primary key (tableId, userId)
);

CREATE INDEX table_people_user ON table_people (userId);
