-- Profile language preference and read receipts on the home screen.
--
-- `profiles.language` stores the FLORES-200 tag the user wants to read and
-- write. Existing users default to Hindi.
--
-- `get_contacts()` gains `last_read_at` so the contact list can distinguish a
-- message that was sent from one that has been read. The return type changes,
-- so the function must be dropped before it is recreated.

alter table public.profiles
    add column if not exists language text not null default 'hin_Deva';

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
     order by coalesce(m.created_at, c.created_at) desc;
$$;
