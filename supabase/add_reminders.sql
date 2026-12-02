-- Run this once in the Supabase SQL Editor if your project was created before reminder support
-- (or if `schema.sql` says the reminders table already exists).
-- New projects only need `schema.sql`.

create table if not exists reminders (
    reminder_id  bigserial primary key,
    group_id     bigint not null references expense_groups (group_id) on delete cascade,
    sender_id    bigint not null references users (user_id),
    recipient_id bigint not null references users (user_id),
    amount_cents integer not null check (amount_cents > 0),
    note         text,
    is_read      boolean not null default false,
    created_at   timestamptz not null default now(),
    read_at      timestamptz,
    check (sender_id <> recipient_id)
);

create index if not exists reminders_recipient_id_created_at_idx
    on reminders (recipient_id, created_at desc);

alter table reminders enable row level security;

drop policy if exists anon_all on reminders;
create policy anon_all on reminders for all to anon using (true) with check (true);

grant all on all tables in schema public to anon;
grant all on all sequences in schema public to anon;

notify pgrst, 'reload schema';
