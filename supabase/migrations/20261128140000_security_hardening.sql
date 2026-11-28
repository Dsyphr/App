-- Security hardening.
--
-- 1. Remove the profile email column.  Emails belong to auth.users and are
--    visible only to the owner through the auth session; exposing them on
--    public.profiles let every authenticated user enumerate everyone's email.
-- 2. Make message identity/content immutable and restrict eng_body to the
--    sender.
-- 3. Make chat membership/identity immutable (last_message_at may still be
--    updated by the message trigger).

-- Replace the signup trigger before dropping the email column so a signup
-- that races the migration cannot hit the old INSERT ... email statement.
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

alter table public.profiles drop column if exists email;

-- Profiles: only the username may change; identity/timestamps are immutable.
create or replace function public.guard_profile_update()
returns trigger
language plpgsql
security invoker
set search_path = public
as $$
begin
    if new.id is distinct from old.id
       or new.created_at is distinct from old.created_at then
        raise exception 'profile identity is immutable' using errcode = '42501';
    end if;
    return new;
end;
$$;

drop trigger if exists profiles_guard_update on public.profiles;
create trigger profiles_guard_update
    before update on public.profiles
    for each row execute function public.guard_profile_update();

-- Messages: body/sender/chat/id/created_at are immutable.  Only the sender
-- may change eng_body; read_at remains updatable by chat members.
create or replace function public.guard_message_update()
returns trigger
language plpgsql
security invoker
set search_path = public
as $$
begin
    if new.id is distinct from old.id
       or new.chat_id is distinct from old.chat_id
       or new.sender_id is distinct from old.sender_id
       or new.body is distinct from old.body
       or new.created_at is distinct from old.created_at then
        raise exception 'message identity/content is immutable' using errcode = '42501';
    end if;

    if new.eng_body is distinct from old.eng_body
       and old.sender_id is distinct from auth.uid() then
        raise exception 'only the sender may set the English pivot' using errcode = '42501';
    end if;

    return new;
end;
$$;

drop trigger if exists messages_guard_update on public.messages;
create trigger messages_guard_update
    before update on public.messages
    for each row execute function public.guard_message_update();

-- Chats: direct-message membership is immutable.  last_message_at is updated
-- by the security-definer message trigger and remains allowed.
create or replace function public.guard_chat_update()
returns trigger
language plpgsql
security invoker
set search_path = public
as $$
begin
    if new.id is distinct from old.id
       or new.user_a is distinct from old.user_a
       or new.user_b is distinct from old.user_b
       or new.created_at is distinct from old.created_at then
        raise exception 'chat membership is immutable' using errcode = '42501';
    end if;
    return new;
end;
$$;

drop trigger if exists chats_guard_update on public.chats;
create trigger chats_guard_update
    before update on public.chats
    for each row execute function public.guard_chat_update();
