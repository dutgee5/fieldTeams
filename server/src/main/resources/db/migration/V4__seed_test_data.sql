WITH ranked AS (
    SELECT id, row_number() OVER (ORDER BY updated_seq, id) AS rn
    FROM field_records
)
UPDATE field_records f
SET
    owner_id = CASE
                   WHEN r.rn <= 10 THEN '1cd8f8c1-b177-4127-b2ba-b87a846e44b0'::uuid -- mehmet
                   WHEN r.rn <= 20 THEN '22403096-1d67-450e-8cc7-dce9c826b66b'::uuid -- veli
                   ELSE                 '3a5e882c-6e34-4260-8518-211c7a6e9cd7'::uuid -- ali
        END,
    team_id = CASE
                  WHEN r.rn <= 20 THEN 'ekip-a'
                  ELSE                 'ekip-b'
        END
    FROM ranked r
WHERE f.id = r.id;