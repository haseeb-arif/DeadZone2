-- Run this once in Supabase: SQL Editor -> New query -> paste -> Run.

create table if not exists shared_readings (
  id uuid primary key,
  user_id text not null,          -- random anonymous ID made on the phone; never readable by others
  network_id text not null,       -- hashed router ID, not the real address
  mbps double precision not null check (mbps >= 0 and mbps <= 2000),
  hour smallint not null check (hour between 0 and 23),
  created_at timestamptz not null default now()
);
create index if not exists shared_readings_network on shared_readings (network_id, created_at desc);

alter table shared_readings enable row level security;
create policy "anyone can add" on shared_readings for insert to anon with check (true);
create policy "anyone can read" on shared_readings for select to anon using (true);

-- Others may read speeds, but never the anonymous user_id.
revoke all on shared_readings from anon;
grant insert on shared_readings to anon;
grant select (id, network_id, mbps, hour, created_at) on shared_readings to anon;

-- Lets a phone delete its own readings. The user_id works like a private key held only by that phone.
create or replace function delete_my_readings(uid text) returns void
language sql security definer as $$
  delete from shared_readings where user_id = uid;
$$;
grant execute on function delete_my_readings(text) to anon;
