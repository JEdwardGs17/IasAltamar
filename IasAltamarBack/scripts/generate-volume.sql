-- 400,000 synthetic transfers sent from the business payroll account 8800004417 (client E-9001),
-- spread over the 13 months before the current Colombian day (section 4.1, performance measurement).
--
-- * Reproducible: amounts and destinations derive from the row number, not from random().
-- * Re-runnable: previously generated rows are deleted first.
-- * Historical data: balances are not modified, and today's daily limit of E-9001 is not consumed.
-- * About 2% are rejected, so the history mixes both statuses as production does.

\timing on

BEGIN;

DELETE FROM transfers
WHERE source_account = '8800004417'
  AND description = 'Synthetic load';

WITH params AS (
    SELECT 400000                                                          AS total,
           date_trunc('day', now() AT TIME ZONE 'America/Bogota') AT TIME ZONE 'America/Bogota' AS today_start
),
window_bounds AS (
    SELECT total,
           today_start - INTERVAL '13 months' AS from_ts,
           today_start                          AS to_ts
    FROM params
),
destinations AS (
    SELECT ARRAY['4570018821', '4570026134', '4570033307', '4570057486', '8800009263'] AS numbers
)
INSERT INTO transfers (client_id, source_account, destination_account, amount, description,
                       status, rejection_reason, created_at)
SELECT 'E-9001',
       '8800004417',
       d.numbers[(1 + g.n % array_length(d.numbers, 1))::int],
       1000 + (g.n * 7919) % 2999001,
       'Synthetic load',
       CASE WHEN g.n % 50 = 0 THEN 'REJECTED' ELSE 'APPLIED' END,
       CASE WHEN g.n % 50 = 0 THEN 'INSUFFICIENT_BALANCE' END,
       date_trunc('second', w.from_ts + (w.to_ts - w.from_ts) * (g.n - 1) / w.total)
FROM window_bounds w
CROSS JOIN destinations d
CROSS JOIN generate_series(1::bigint, (SELECT total FROM params)) AS g(n);

COMMIT;

ANALYZE transfers;

SELECT count(*)        AS synthetic_transfers,
       min(created_at) AS oldest,
       max(created_at) AS newest
FROM transfers
WHERE source_account = '8800004417';
