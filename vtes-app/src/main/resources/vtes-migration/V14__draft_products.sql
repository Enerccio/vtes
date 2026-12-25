-- What is opened in a draft, made by the users (products.StoredProduct): cubes and boosters. The official boosters come with the app
CREATE TABLE draft_products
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
    description  clob,
    shared       boolean      not null,
    content      clob         not null
);

CREATE INDEX draft_products_user ON draft_products (userId);

CREATE TABLE draft_products_SEQ
(
    next_val bigint
);
INSERT INTO draft_products_SEQ (next_val) VALUES (1);
