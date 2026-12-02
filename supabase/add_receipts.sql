-- Run this once in the Supabase SQL Editor if your project was created before receipt support
-- (or if `schema.sql` says the receipts table already exists).
-- New projects only need `schema.sql`.

create table if not exists receipts (
    receipt_id   bigserial primary key,
    expense_id   bigint not null references expenses (expense_id) on delete cascade,
    file_name    text not null,
    content_type text not null default 'image/jpeg',
    image_data   text not null check (length(image_data) > 0),
    uploaded_by  bigint not null references users (user_id),
    created_at   timestamptz not null default now()
);

create index if not exists receipts_expense_id_idx on receipts (expense_id);

alter table receipts enable row level security;

drop policy if exists anon_all on receipts;
create policy anon_all on receipts for all to anon using (true) with check (true);

grant all on all tables in schema public to anon;
grant all on all sequences in schema public to anon;

notify pgrst, 'reload schema';
