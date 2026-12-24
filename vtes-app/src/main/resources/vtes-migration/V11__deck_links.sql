-- The links under which a deck is shown to anyone who has them (decks.StoredLink); revoking one deletes its row
CREATE TABLE deck_links
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    deckId       bigint,
    token        varchar(64) not null
        unique,
    expires      timestamp,
    withLogin    boolean     not null,
    withAbout    boolean     not null,
    cards        clob
);

CREATE INDEX deck_links_deck ON deck_links (deckId);

CREATE TABLE deck_links_SEQ
(
    next_val bigint
);
INSERT INTO deck_links_SEQ (next_val) VALUES (1);
