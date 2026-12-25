-- The tests of products for drafts by bots (producttests.StoredProductTest): what is tested, and what came of it. Their runs are files (producttests.RunFiles)
CREATE TABLE product_tests
(
    id           bigint       not null
        primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null
        unique,
    userId       bigint,
    product      varchar(255) not null,
    name         varchar(255) not null,
    state        varchar(20)  not null,
    ended        timestamp,
    runs         integer      not null,
    done         integer      not null,
    problem      clob,
    sheet        clob         not null,
    report       clob
);

CREATE INDEX product_tests_user ON product_tests (userId);

CREATE TABLE product_tests_SEQ
(
    next_val bigint
);
INSERT INTO product_tests_SEQ (next_val) VALUES (1);
