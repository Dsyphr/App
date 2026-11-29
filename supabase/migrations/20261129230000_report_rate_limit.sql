-- Reports are user-submitted and need their own throttle. Stamp the server
-- time and allow at most 10 reports per reporter in a rolling hour.

create index if not exists reports_reporter_created_idx
    on public.reports (reporter_id, created_at desc);

create or replace function public.guard_report_rate()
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
      from public.reports
     where reporter_id = new.reporter_id
       and created_at > now() - interval '1 hour';

    if recent >= 10 then
        raise exception 'Too many reports. Try again later.'
            using errcode = 'P0001';
    end if;

    return new;
end;
$$;

drop trigger if exists reports_rate_guard on public.reports;
create trigger reports_rate_guard
    before insert on public.reports
    for each row execute function public.guard_report_rate();
