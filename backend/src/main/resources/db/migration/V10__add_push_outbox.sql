create table push_events (
    id varchar(40) primary key,
    user_id varchar(40) not null references app_users(id) on delete cascade,
    pair_id varchar(40) not null references family_pairs(id) on delete cascade,
    assignment_id varchar(40) references assignments(id) on delete cascade,
    service_date date not null,
    kind varchar(30) not null,
    event_key varchar(160) not null unique,
    created_at timestamp(6) with time zone not null
);
create index idx_push_events_user_date on push_events(user_id, service_date, kind);
create table push_deliveries (
    id varchar(40) primary key,
    event_id varchar(40) not null references push_events(id) on delete cascade,
    token_hash varchar(64) not null references push_tokens(token_hash) on delete cascade,
    token_registered_at timestamp(6) with time zone not null,
    status varchar(16) not null default 'PENDING',
    attempts integer not null default 0,
    next_attempt_at timestamp(6) with time zone not null,
    claim_id varchar(36),
    lease_until timestamp(6) with time zone,
    constraint uk_push_delivery_event_token unique(event_id, token_hash)
);
create index idx_push_deliveries_due on push_deliveries(status, next_attempt_at);
