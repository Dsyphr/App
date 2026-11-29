-- Close the chat-ID squatting path and make the message rate guard
-- tamper-resistant. Existing rows are not scanned: the new check constraint
-- is NOT VALID but is enforced for every new insert/update.

do $$
begin
    if not exists (
        select 1 from pg_constraint
         where conname = 'chats_id_matches_members'
           and conrelid = 'public.chats'::regclass
    ) then
        alter table public.chats
            add constraint chats_id_matches_members
            check (id = public.dm_chat_id(user_a, user_b)) not valid;
    end if;
end;
$$;

-- Force the server clock before counting. A modified client can no longer
-- backdate messages to evade the rolling-minute limit or pin a chat preview.
create or replace function public.guard_message_rate()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    recent integer;
begin
    new.created_at := now();

    select count(*) into recent
      from public.messages
     where sender_id = new.sender_id
       and created_at > now() - interval '1 minute';

    if recent >= 60 then
        raise exception 'Too many messages. Try again in a minute.'
            using errcode = 'P0001';
    end if;

    return new;
end;
$$;

drop trigger if exists messages_rate_guard on public.messages;
create trigger messages_rate_guard
    before insert on public.messages
    for each row execute function public.guard_message_rate();
