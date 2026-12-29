alter table app_users add column question_reminder_enabled boolean not null default true;
alter table app_users add column question_reminder_time varchar(5) not null default '20:00';
alter table app_users add column partner_answer_enabled boolean not null default true;

create table push_tokens (
    token_hash varchar(64) not null,
    token varchar(4096) not null,
    user_id varchar(40) not null,
    registered_at timestamp(6) with time zone not null,
    constraint pk_push_tokens primary key (token_hash),
    constraint fk_push_tokens_user foreign key (user_id) references app_users (id) on delete cascade
);

create index idx_push_tokens_user on push_tokens (user_id);
