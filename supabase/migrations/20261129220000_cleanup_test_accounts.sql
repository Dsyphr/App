-- Remove the pre-1.0 test fixtures from the hosted beta project.
-- Deleting auth users cascades through profiles, contacts, chats, messages,
-- blocks, reports and device tokens.

delete from auth.users
 where email like 'e2e.%'
    or email like 'e2e\_%' escape '\'
    or email in (
        'aarav.sharma.demo@gmail.com',
        'priya.nair.demo@gmail.com',
        'rohan.das.demo@gmail.com',
        'meera.iyer.demo@gmail.com',
        'ananya.rao.demo@gmail.com',
        'kabir.singh.demo@gmail.com',
        'diya.menon.demo@gmail.com'
    );

select count(*) as remaining_test_accounts
  from auth.users
 where email like 'e2e.%'
    or email like 'e2e\_%' escape '\'
    or email in (
        'aarav.sharma.demo@gmail.com',
        'priya.nair.demo@gmail.com',
        'rohan.das.demo@gmail.com',
        'meera.iyer.demo@gmail.com',
        'ananya.rao.demo@gmail.com',
        'kabir.singh.demo@gmail.com',
        'diya.menon.demo@gmail.com'
    );
