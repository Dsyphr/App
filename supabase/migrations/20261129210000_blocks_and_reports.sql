-- User safety: one-way blocks and abuse reports.
--
-- A block hides the pair from each other's Home list and stops new messages in
-- either direction. Reports are readable by their reporter and by the service
-- role for moderation.

create table if not exists public.blocks (
    blocker_id uuid not null references public.profiles(id) on delete cascade,
    blocked_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (blocker_id, blocked_id),
    constraint blocks_not_self check (blocker_id <> blocked_id)
);

create index if not exists blocks_blocked_idx on public.blocks (blocked_id);
alter table public.blocks enable row level security;

drop policy if exists blocks_select on public.blocks;
create policy blocks_select on public.blocks
    for select to authenticated using (blocker_id = auth.uid());

drop policy if exists blocks_insert on public.blocks;
create policy blocks_insert on public.blocks
    for insert to authenticated with check (blocker_id = auth.uid());

drop policy if exists blocks_delete on public.blocks;
create policy blocks_delete on public.blocks
    for delete to authenticated using (blocker_id = auth.uid());

create table if not exists public.reports (
    id          uuid primary key default gen_random_uuid(),
    reporter_id uuid not null references public.profiles(id) on delete cascade,
    reported_id uuid not null references public.profiles(id) on delete cascade,
    reason      text not null,
    details     text,
    created_at  timestamptz not null default now(),
    handled_at  timestamptz,
    constraint reports_not_self check (reporter_id <> reported_id),
    constraint reports_reason_len check (char_length(reason) between 1 and 64),
    constraint reports_details_len check (details is null or char_length(details) <= 1000)
);

create index if not exists reports_reported_idx on public.reports (reported_id, created_at desc);
alter table public.reports enable row level security;

drop policy if exists reports_insert on public.reports;
create policy reports_insert on public.reports
    for insert to authenticated with check (reporter_id = auth.uid());

drop policy if exists reports_select on public.reports;
create policy reports_select on public.reports
    for select to authenticated using (reporter_id = auth.uid());

grant select, insert, delete on public.blocks to authenticated;
grant select, insert on public.reports to authenticated;

-- Re-hide blocked chats from reads and stop messages in either direction.
drop policy if exists chats_select on public.chats;
create policy chats_select on public.chats
    for select to authenticated
    using (
        auth.uid() in (user_a, user_b)
        and not exists (
            select 1 from public.blocks b
             where (b.blocker_id = auth.uid() and b.blocked_id in (user_a, user_b))
                or (b.blocked_id = auth.uid() and b.blocker_id in (user_a, user_b))
        )
    );

drop policy if exists messages_select on public.messages;
create policy messages_select on public.messages
    for select to authenticated
    using (
        exists (
            select 1 from public.chats c
             where c.id = messages.chat_id
               and auth.uid() in (c.user_a, c.user_b)
               and not exists (
                   select 1 from public.blocks b
                    where (b.blocker_id = auth.uid() and b.blocked_id in (c.user_a, c.user_b))
                       or (b.blocked_id = auth.uid() and b.blocker_id in (c.user_a, c.user_b))
               )
        )
    );

create or replace function public.guard_message_blocks()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    other uuid;
begin
    select case when c.user_a = new.sender_id then c.user_b else c.user_a end
      into other
      from public.chats c
     where c.id = new.chat_id;

    if other is not null and exists (
        select 1 from public.blocks b
         where (b.blocker_id = new.sender_id and b.blocked_id = other)
            or (b.blocker_id = other and b.blocked_id = new.sender_id)
    ) then
        raise exception 'Messaging is blocked' using errcode = 'P0001';
    end if;

    return new;
end;
$$;

drop trigger if exists messages_block_guard on public.messages;
create trigger messages_block_guard
    before insert on public.messages
    for each row execute function public.guard_message_blocks();

-- A preview replay can start from the 6-column init version of this RPC, and
-- Postgres cannot change a returns-table type with `create or replace`.
drop function if exists public.get_contacts();

create function public.get_contacts()
returns table (
    contact_id      uuid,
    username        text,
    last_body       text,
    last_eng_body   text,
    last_sender_id  uuid,
    last_created_at timestamptz,
    last_read_at    timestamptz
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
           m.created_at,
           m.read_at
      from public.contacts c
      join public.profiles p on p.id = c.contact_id
      left join lateral (
          select mm.body, mm.eng_body, mm.sender_id, mm.created_at, mm.read_at
            from public.messages mm
           where mm.chat_id = public.dm_chat_id(c.owner_id, c.contact_id)
           order by mm.created_at desc
           limit 1
      ) m on true
     where c.owner_id = auth.uid()
       and not exists (
           select 1 from public.blocks b
            where (b.blocker_id = c.owner_id and b.blocked_id = c.contact_id)
               or (b.blocker_id = c.contact_id and b.blocked_id = c.owner_id)
       )
     order by coalesce(m.created_at, c.created_at) desc;
$$;
