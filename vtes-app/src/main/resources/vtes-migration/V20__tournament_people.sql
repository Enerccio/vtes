-- Tournaments of several people: the token of the link to one that has not begun, null for none, and who takes or took part in it, its owner among them
ALTER TABLE tournaments ADD COLUMN token varchar(64);

CREATE UNIQUE INDEX tournaments_token ON tournaments (token);

CREATE TABLE tournament_people
(
    tournamentId bigint not null,
    userId       bigint not null,
    primary key (tournamentId, userId)
);

CREATE INDEX tournament_people_user ON tournament_people (userId);

INSERT INTO tournament_people (tournamentId, userId)
SELECT id, userId
FROM tournaments
WHERE userId IS NOT NULL;
