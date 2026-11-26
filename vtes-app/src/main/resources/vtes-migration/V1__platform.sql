-- The platform's tables, the app's first migration: marginalia-platform's test migrations (platform-test-migration,
-- V1 and V2 there) folded into one, since this app had no schema before them. A later change of a platform table is
-- copied here as a new migration of the app. Hibernate's helper tables for bulk mutations (HTE_*, HT_*) are at the
-- end: the persistence unit turns off their creation at startup, so a new entity hierarchy needs its own here.
-- Marginalia schema version: 32

CREATE TABLE users
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    fullName     clob,
    isAdmin      boolean     not null,
    login        varchar(64)
        unique,
    passwordHash clob,
    savedLogins  clob
, failedLogins int NOT NULL DEFAULT 0, lockedUntil bigint NOT NULL DEFAULT 0);

CREATE TABLE resources
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    hash         clob,
    mimeType     varchar(255),
    originalName clob,
    path         varchar(255),
    size         bigint      not null,
    userId       bigint
, objectId BIGINT, clazz VARCHAR(255));

CREATE TABLE settings
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    DTYPE           varchar(255),
    key             varchar(64),
    userId          bigint
, _fulltext clob);

CREATE TABLE ais
(
    id                  bigint      not null
        primary key,
    creation            timestamp,
    is_deleted          boolean     not null,
    modification        timestamp,
    uuid                varchar(36) not null
        unique,
    extendedContent     blob,
    ai_type             tinyint,
    enabledReasoning    boolean,
    jailbreak           clob,
    maxCompletionTokens integer,
    maxContext          integer,
    name                clob,
    needsJailbreak      boolean,
    reasoningEffort     varchar(255),
    userId              bigint
, _fulltext clob, shared boolean not null default false);

CREATE TABLE ais_openaicompat
(
    apiKey    clob,
    model     clob,
    modelName clob,
    uri       clob,
    id        bigint not null
        primary key
);

CREATE TABLE ais_extension
(
    extensionId varchar(255) not null,
    id          bigint       not null
        primary key
);

CREATE TABLE "protocols"
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    maxTokens       integer,
    name            clob,
    protocolType    tinyint,
    replyTokens     integer,
    userId          bigint
, _fulltext clob, shared boolean not null default false);

CREATE TABLE protocols_chatcompletion
(
    id bigint not null
        primary key
);

CREATE TABLE tags
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    value           varchar(255),
    userId          bigint
, _fulltext clob);

CREATE TABLE t2e
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    clazz           varchar(255),
    negative        boolean,
    objectId        bigint,
    userId          bigint,
    tag_id          bigint
, _fulltext clob);

CREATE TABLE "usages"
(
    id                    bigint      not null primary key,
    creation              timestamp,
    is_deleted            boolean     not null,
    modification          timestamp,
    uuid                  varchar(36) not null unique,
    userId                bigint,
    ai_id                 bigint,
    prefillTokens         bigint      not null default 0,
    generatedTokens       bigint      not null default 0,
    requests              bigint      not null default 0,
    lastUsed              timestamp,
    periodPrefillTokens   bigint      not null default 0,
    periodGeneratedTokens bigint      not null default 0
);

CREATE TABLE jobs
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    userId       bigint,
    ownerLogin   varchar(255),
    kind         varchar(64)  not null,
    label        varchar(255),
    status       varchar(16)  not null,
    startedAt    timestamp    not null,
    endedAt      timestamp,
    callCount    integer      not null default 0,
    failedCalls  integer      not null default 0
);

CREATE TABLE job_calls
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    job_id       bigint       not null REFERENCES jobs (id),
    callType     varchar(16)  not null,
    backend      varchar(255),
    model        varchar(255),
    status       varchar(16)  not null,
    startedAt    timestamp    not null,
    endedAt      timestamp,
    error        varchar(1000)
);

CREATE TABLE gpus
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    name         varchar(255) not null
, used_outside boolean not null default 0);

CREATE TABLE gpu_steps
(
    id             bigint        not null primary key,
    creation       timestamp,
    is_deleted     boolean       not null,
    modification   timestamp,
    uuid           varchar(36)   not null unique,
    name           varchar(255)  not null,
    url            varchar(2000) not null,
    method         varchar(16)   not null,
    headers        clob,
    body           clob,
    timeoutSeconds integer       not null default 0,
    waitSeconds    integer       not null default 0
);

CREATE TABLE gpu_locks
(
    id            bigint       not null primary key,
    creation      timestamp,
    is_deleted    boolean      not null,
    modification  timestamp,
    uuid          varchar(36)  not null unique,
    name          varchar(255) not null,
    gpu_id        bigint       not null REFERENCES gpus (id),
    maxConcurrent integer      not null default 0
);

CREATE TABLE gpu_lock_acquire_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

CREATE TABLE gpu_lock_release_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

-- The always steps of a GPU lock, in order: they run before every job of the lock, whether the GPU holds it or not (before its acquire steps
-- when it does not), for what must be made sure of each time (another program on the same server may have loaded a model of its own).
CREATE TABLE gpu_lock_always_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

CREATE TABLE permissions
(
    id              bigint      not null primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    permissionType  varchar(64) not null,
    holder_id       bigint,
    granted         boolean     not null default false
);

CREATE TABLE api_keys
(
    id              bigint       not null primary key,
    creation        timestamp,
    is_deleted      boolean      not null,
    modification    timestamp,
    uuid            varchar(36)  not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    name            varchar(255) not null,
    keyPrefix       varchar(32)  not null unique,
    secretHash      varchar(64)  not null
);

CREATE TABLE users_SEQ
(
    next_val bigint
);

CREATE TABLE resources_SEQ
(
    next_val bigint
);

CREATE TABLE settings_SEQ
(
    next_val bigint
);

CREATE TABLE ais_SEQ
(
    next_val bigint
);

CREATE TABLE protocols_SEQ
(
    next_val bigint
);

CREATE TABLE tags_SEQ
(
    next_val bigint
);

CREATE TABLE t2e_SEQ
(
    next_val bigint
);

CREATE TABLE usages_SEQ
(
    next_val bigint
);

CREATE TABLE jobs_SEQ
(
    next_val bigint
);

CREATE TABLE job_calls_SEQ
(
    next_val bigint
);

CREATE TABLE gpus_SEQ
(
    next_val bigint
);

CREATE TABLE gpu_steps_SEQ
(
    next_val bigint
);

CREATE TABLE gpu_locks_SEQ
(
    next_val bigint
);

CREATE TABLE permissions_SEQ
(
    next_val bigint
);

CREATE TABLE api_keys_SEQ
(
    next_val bigint
);

INSERT INTO users_SEQ (next_val) VALUES (1);

INSERT INTO resources_SEQ (next_val) VALUES (1);

INSERT INTO settings_SEQ (next_val) VALUES (1);

INSERT INTO ais_SEQ (next_val) VALUES (1);

INSERT INTO protocols_SEQ (next_val) VALUES (1);

INSERT INTO tags_SEQ (next_val) VALUES (1);

INSERT INTO t2e_SEQ (next_val) VALUES (1);

INSERT INTO usages_SEQ (next_val) VALUES (1);

INSERT INTO jobs_SEQ (next_val) VALUES (1);

INSERT INTO job_calls_SEQ (next_val) VALUES (1);

INSERT INTO gpus_SEQ (next_val) VALUES (1);

INSERT INTO gpu_steps_SEQ (next_val) VALUES (1);

INSERT INTO gpu_locks_SEQ (next_val) VALUES (1);

INSERT INTO permissions_SEQ (next_val) VALUES (1);

INSERT INTO api_keys_SEQ (next_val) VALUES (1);

CREATE INDEX user_is_deleted_idx
    on users (is_deleted);

CREATE INDEX ix_resources_object ON resources (clazz, objectId);

CREATE INDEX ix_resources_user_hash ON resources (userId, hash);

CREATE INDEX ix_resources_user_list ON resources (userId, is_deleted, creation);

CREATE INDEX resource_is_deleted_ix
    on resources (is_deleted);

CREATE INDEX ix_settings_key_user ON settings (key, userId);

CREATE INDEX ai_is_deleted_idx
    on ais (is_deleted);

CREATE INDEX ai_type_idx
    on ais (ai_type);

CREATE INDEX ix_ais_shared ON ais (shared, is_deleted);

CREATE INDEX ix_ais_user ON ais (userId, is_deleted);

CREATE INDEX ix_protocols_shared ON protocols (shared, is_deleted);

CREATE INDEX ix_protocols_user ON protocols (userId, is_deleted);

CREATE INDEX protocol_is_deleted_idx ON protocols (is_deleted);

CREATE INDEX ix_tags_user ON tags (userId, is_deleted);

CREATE INDEX ix_t2e_object ON t2e (objectId, clazz, negative);

CREATE INDEX ix_t2e_tag ON t2e (tag_id, clazz, negative);

CREATE INDEX ix_usages_user ON usages (userId, is_deleted);

CREATE UNIQUE INDEX ux_usages_ai_user ON usages (ai_id, userId);

CREATE INDEX ix_jobs_started ON jobs (startedAt);

CREATE INDEX ix_jobs_user ON jobs (userId, startedAt);

CREATE INDEX ix_job_calls_job ON job_calls (job_id, startedAt);

CREATE INDEX ix_gpu_locks_gpu ON gpu_locks (gpu_id);

CREATE INDEX ix_permissions_holder ON permissions (holder_id, permissionType, is_deleted);

CREATE INDEX ix_api_keys_owner ON api_keys (userId, is_deleted);

-- Hibernate's helper tables for bulk updates and deletes (its persistent mutation strategy on SQLite: one per entity
-- table, rows keyed by session), as Hibernate 7.3 generates them for this persistence unit.
CREATE TABLE HTE_ais(aiType tinyint, deleted boolean, enabledReasoning boolean, maxCompletionTokens integer, maxContext integer, needsJailbreak boolean, rn_ integer not null, shared boolean, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), _fulltext clob, extendedContent blob, jailbreak clob, name clob, reasoningEffort varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_ais_extension(aiType tinyint, deleted boolean, enabledReasoning boolean, maxCompletionTokens integer, maxContext integer, needsJailbreak boolean, rn_ integer not null, shared boolean, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), _fulltext clob, extendedContent blob, extensionId varchar(255), jailbreak clob, name clob, reasoningEffort varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_ais_openaicompat(aiType tinyint, deleted boolean, enabledReasoning boolean, maxCompletionTokens integer, maxContext integer, needsJailbreak boolean, rn_ integer not null, shared boolean, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), _fulltext clob, apiKey clob, extendedContent blob, jailbreak clob, model clob, modelName clob, name clob, reasoningEffort varchar(255), uri clob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_api_keys(deleted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, owner_id bigint, keyPrefix varchar(32), hib_sess_id char not null, uuid varchar(36), secretHash varchar(64), _fulltext clob, extendedContent blob, name varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_gpu_locks(deleted boolean, maxConcurrent integer, rn_ integer not null, creation timestamp, gpu_id bigint, id bigint, modification timestamp, hib_sess_id char not null, uuid varchar(36), name varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_gpu_steps(deleted boolean, rn_ integer not null, timeoutSeconds integer, waitSeconds integer, creation timestamp, id bigint, modification timestamp, method varchar(16), hib_sess_id char not null, uuid varchar(36), url varchar(2000), body clob, headers clob, name varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_gpus(deleted boolean, rn_ integer not null, usedOutside boolean, creation timestamp, id bigint, modification timestamp, hib_sess_id char not null, uuid varchar(36), name varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_job_calls(deleted boolean, rn_ integer not null, creation timestamp, endedAt timestamp, id bigint, job_id bigint, modification timestamp, startedAt timestamp, callType varchar(16), status varchar(16), hib_sess_id char not null, uuid varchar(36), error varchar(1000), backend varchar(255), model varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_jobs(callCount integer, deleted boolean, failedCalls integer, rn_ integer not null, creation timestamp, endedAt timestamp, id bigint, modification timestamp, owner_id bigint, startedAt timestamp, status varchar(16), hib_sess_id char not null, uuid varchar(36), kind varchar(64), label varchar(255), ownerLogin varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_permissions(deleted boolean, granted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, owner_id bigint, permissionHolder_id bigint, hib_sess_id char not null, uuid varchar(36), permissionType varchar(64), _fulltext clob, extendedContent blob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_protocols(deleted boolean, maxTokens integer, protocolType tinyint, replyTokens integer, rn_ integer not null, shared boolean, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), _fulltext clob, extendedContent blob, name clob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_protocols_chatcompletion(deleted boolean, maxTokens integer, protocolType tinyint, replyTokens integer, rn_ integer not null, shared boolean, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), _fulltext clob, extendedContent blob, name clob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_resources(deleted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, objectId bigint, owner_id bigint, size bigint, hib_sess_id char not null, uuid varchar(36), clazz varchar(255), hash clob, mimeType varchar(255), originalName clob, path varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_settings(deleted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), key varchar(64), _fulltext clob, dtype varchar(255), extendedContent blob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_settings1(deleted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), key varchar(64), _fulltext clob, dtype varchar(255), extendedContent blob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_settings2(deleted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), key varchar(64), _fulltext clob, dtype varchar(255), extendedContent blob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_settings3(deleted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), key varchar(64), _fulltext clob, dtype varchar(255), extendedContent blob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_t2e(deleted boolean, negative boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, objectId bigint, owner_id bigint, tag_id bigint, hib_sess_id char not null, uuid varchar(36), _fulltext clob, clazz varchar(255), extendedContent blob, primary key (rn_, hib_sess_id));
CREATE TABLE HTE_tags(deleted boolean, rn_ integer not null, creation timestamp, id bigint, modification timestamp, owner_id bigint, hib_sess_id char not null, uuid varchar(36), _fulltext clob, extendedContent blob, value varchar(255), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_usages(deleted boolean, rn_ integer not null, ai_id bigint, creation timestamp, generatedTokens bigint, id bigint, lastUsed timestamp, modification timestamp, owner_id bigint, periodGeneratedTokens bigint, periodPrefillTokens bigint, prefillTokens bigint, requests bigint, hib_sess_id char not null, uuid varchar(36), primary key (rn_, hib_sess_id));
CREATE TABLE HTE_users(deleted boolean, failedLogins integer, isAdmin boolean, rn_ integer not null, creation timestamp, id bigint, lockedUntil bigint, modification timestamp, hib_sess_id char not null, uuid varchar(36), login varchar(64), fullName clob, passwordHash clob, savedLogins clob, primary key (rn_, hib_sess_id));
CREATE TABLE HT_ais(id bigint not null, hib_sess_id char not null, primary key (id, hib_sess_id));
CREATE TABLE HT_protocols(id bigint not null, hib_sess_id char not null, primary key (id, hib_sess_id));
