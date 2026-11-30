-- Dsyphr initial Supabase schema.
--
-- Apply with the Supabase SQL editor or `supabase db push`.
-- The project uses Supabase Auth for identity; `profiles.id` references
-- `auth.users.id`.

create extension if not exists pgcrypto;

-- ---------------------------------------------------------------- profiles

create table if not exists public.profiles (
    id         uuid primary key references auth.users(id) on delete cascade,
    username   text not null,
    created_at timestamptz not null default now()
);

create unique index if not exists profiles_username_lower_idx
    on public.profiles (lower(username));

-- Keep usernames unique without making the client race-prone.
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    desired   text;
    candidate text;
    suffix    integer := 1;
begin
    desired := nullif(new.raw_user_meta_data ->> 'username', '');
    if desired is null then
        desired := split_part(coalesce(new.email, 'user'), '@', 1);
    end if;

    candidate := desired;
    while exists (
        select 1 from public.profiles p where lower(p.username) = lower(candidate)
    ) loop
        candidate := desired || '_' || suffix::text;
        suffix := suffix + 1;
    end loop;

    insert into public.profiles (id, username)
    values (new.id, candidate)
    on conflict (id) do nothing;

    return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
    after insert on auth.users
    for each row execute function public.handle_new_user();

create or replace function public.username_available(candidate text)
returns boolean
language sql
security definer
stable
set search_path = public
as $$
    select not exists (
        select 1 from public.profiles p
        where lower(p.username) = lower(candidate)
    );
$$;

-- ---------------------------------------------------------------- contacts

create table if not exists public.contacts (
    owner_id   uuid not null references public.profiles(id) on delete cascade,
    contact_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (owner_id, contact_id),
    constraint contacts_not_self check (owner_id <> contact_id)
);

create index if not exists contacts_owner_idx on public.contacts (owner_id);

-- ------------------------------------------------------------------ chats

-- The app uses the deterministic id `least(uid_a, uid_b)_greatest(...)`.
create or replace function public.dm_chat_id(a uuid, b uuid)
returns text
language sql
immutable
set search_path = public
as $$
    select least(a::text, b::text) || '_' || greatest(a::text, b::text);
$$;

create table if not exists public.chats (
    id              text primary key,
    user_a          uuid not null references public.profiles(id) on delete cascade,
    user_b          uuid not null references public.profiles(id) on delete cascade,
    created_at      timestamptz not null default now(),
    last_message_at timestamptz,
    constraint chats_distinct_users check (user_a <> user_b),
    constraint chats_ordered_users check (user_a < user_b)
);

-- --------------------------------------------------------------- messages

create table if not exists public.messages (
    id         uuid primary key default gen_random_uuid(),
    chat_id    text not null references public.chats(id) on delete cascade,
    sender_id  uuid not null references public.profiles(id) on delete cascade,
    body       text not null,
    eng_body   text,
    created_at timestamptz not null default now(),
    read_at    timestamptz
);

create index if not exists messages_chat_created_idx
    on public.messages (chat_id, created_at desc);

create or replace function public.touch_chat_last_message()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    update public.chats
       set last_message_at = new.created_at
     where id = new.chat_id;
    return new;
end;
$$;

drop trigger if exists messages_touch_chat on public.messages;
create trigger messages_touch_chat
    after insert on public.messages
    for each row execute function public.touch_chat_last_message();

-- ---------------------------------------------------------- device tokens

create table if not exists public.device_tokens (
    user_id    uuid not null references public.profiles(id) on delete cascade,
    token      text not null,
    platform   text not null default 'android',
    updated_at timestamptz not null default now(),
    primary key (user_id, token)
);

create index if not exists device_tokens_user_idx on public.device_tokens (user_id);

-- ----------------------------------------------------------- home screen RPC

-- Returns the caller's contacts with the newest message in the deterministic
-- DM chat. `security invoker` keeps the query subject to RLS.
--
-- A preview branch can start from a later schema that already has the
-- 7-column version, so drop it before creating this one.
drop function if exists public.get_contacts();

create function public.get_contacts()
returns table (
    contact_id      uuid,
    username        text,
    last_body       text,
    last_eng_body   text,
    last_sender_id  uuid,
    last_created_at timestamptz
)
language sql
security invoker
stable
set search_path = public
as $$
    select p.id,
           p.username,
           m.body,
           m.eng_body,
           m.sender_id,
           m.created_at
      from public.contacts c
      join public.profiles p on p.id = c.contact_id
      left join lateral (
          select mm.body, mm.eng_body, mm.sender_id, mm.created_at
            from public.messages mm
           where mm.chat_id = public.dm_chat_id(c.owner_id, c.contact_id)
           order by mm.created_at desc
           limit 1
      ) m on true
     where c.owner_id = auth.uid()
     order by coalesce(m.created_at, c.created_at) desc;
$$;

-- ------------------------------------------------------------------- RLS

alter table public.profiles      enable row level security;
alter table public.contacts      enable row level security;
alter table public.chats         enable row level security;
alter table public.messages      enable row level security;
alter table public.device_tokens enable row level security;

drop policy if exists profiles_select on public.profiles;
create policy profiles_select on public.profiles
    for select to authenticated using (true);

drop policy if exists profiles_update on public.profiles;
create policy profiles_update on public.profiles
    for update to authenticated
    using (id = auth.uid()) with check (id = auth.uid());

drop policy if exists contacts_select on public.contacts;
create policy contacts_select on public.contacts
    for select to authenticated using (owner_id = auth.uid());

drop policy if exists contacts_insert on public.contacts;
create policy contacts_insert on public.contacts
    for insert to authenticated with check (owner_id = auth.uid());

drop policy if exists contacts_delete on public.contacts;
create policy contacts_delete on public.contacts
    for delete to authenticated using (owner_id = auth.uid());

drop policy if exists chats_select on public.chats;
create policy chats_select on public.chats
    for select to authenticated
    using (auth.uid() in (user_a, user_b));

drop policy if exists chats_insert on public.chats;
create policy chats_insert on public.chats
    for insert to authenticated
    with check (auth.uid() in (user_a, user_b));

drop policy if exists chats_update on public.chats;
create policy chats_update on public.chats
    for update to authenticated
    using (auth.uid() in (user_a, user_b))
    with check (auth.uid() in (user_a, user_b));

drop policy if exists messages_select on public.messages;
create policy messages_select on public.messages
    for select to authenticated
    using (exists (
        select 1 from public.chats c
         where c.id = messages.chat_id
           and auth.uid() in (c.user_a, c.user_b)
    ));

drop policy if exists messages_insert on public.messages;
create policy messages_insert on public.messages
    for insert to authenticated
    with check (
        sender_id = auth.uid()
        and exists (
            select 1 from public.chats c
             where c.id = messages.chat_id
               and auth.uid() in (c.user_a, c.user_b)
        )
    );

drop policy if exists messages_update on public.messages;
create policy messages_update on public.messages
    for update to authenticated
    using (exists (
        select 1 from public.chats c
         where c.id = messages.chat_id
           and auth.uid() in (c.user_a, c.user_b)
    ))
    with check (exists (
        select 1 from public.chats c
         where c.id = messages.chat_id
           and auth.uid() in (c.user_a, c.user_b)
    ));

drop policy if exists messages_delete on public.messages;
create policy messages_delete on public.messages
    for delete to authenticated
    using (sender_id = auth.uid());

drop policy if exists device_tokens_all on public.device_tokens;
create policy device_tokens_all on public.device_tokens
    for all to authenticated
    using (user_id = auth.uid())
    with check (user_id = auth.uid());

-- ------------------------------------------------------------------ grants

grant usage on schema public to anon, authenticated;
grant select, update on public.profiles to authenticated;
grant select, insert, update, delete on public.contacts to authenticated;
grant select, insert, update on public.chats to authenticated;
grant select, insert, update, delete on public.messages to authenticated;
grant select, insert, update, delete on public.device_tokens to authenticated;
grant execute on function public.get_contacts() to authenticated;
grant execute on function public.username_available(text) to anon, authenticated;
grant execute on function public.dm_chat_id(uuid, uuid) to authenticated;

-- --------------------------------------------------------------- realtime

do $$
begin
    alter publication supabase_realtime add table public.messages;
exception
    when duplicate_object then null;
end $$;

do $$
begin
    alter publication supabase_realtime add table public.chats;
exception
    when duplicate_object then null;
end $$;
