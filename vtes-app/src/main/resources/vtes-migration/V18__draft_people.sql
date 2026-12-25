-- Several people in one draft: the token of the link to it, null for none, and who sits in it, its owner among them
ALTER TABLE drafts ADD COLUMN token varchar(64);

CREATE UNIQUE INDEX drafts_token ON drafts (token);

CREATE TABLE draft_people
(
    draftId bigint not null,
    userId  bigint not null,
    primary key (draftId, userId)
);

CREATE INDEX draft_people_user ON draft_people (userId);

INSERT INTO draft_people (draftId, userId)
SELECT id, userId
FROM drafts
WHERE userId IS NOT NULL;
