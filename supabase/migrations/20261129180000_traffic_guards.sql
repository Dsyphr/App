-- Traffic guards for the first public release.
--
-- Keep a single sender from flooding the database/Realtime/FCM path, and keep
-- the device-token table bounded. Both guards are intentionally generous for
-- normal chat use and fail with a normal PostgREST error when exceeded.

-- Message rate limiting ------------------------------------------------

create index if not exists messages_sender_created_idx
    on public.messages (sender_id, created_at desc);

create or replace function public.guard_message_rate()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    recent integer;
begin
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

-- Device token hygiene --------------------------------------------------

create or replace function public.set_device_token_timestamp()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    new.updated_at := now();
    return new;
end;
$$;

drop trigger if exists device_tokens_timestamp on public.device_tokens;
create trigger device_tokens_timestamp
    before insert or update on public.device_tokens
    for each row execute function public.set_device_token_timestamp();

create or replace function public.prune_device_tokens()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    delete from public.device_tokens
     where user_id = new.user_id
       and token not in (
           select token
             from public.device_tokens
            where user_id = new.user_id
            order by updated_at desc
            limit 10
       );

    return new;
end;
$$;

drop trigger if exists device_tokens_prune on public.device_tokens;
create trigger device_tokens_prune
    after insert on public.device_tokens
    for each row execute function public.prune_device_tokens();
