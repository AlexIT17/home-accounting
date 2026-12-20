-- NFR-01. Использовать только в пустой тестовой базе приложения 1.1.
PRAGMA foreign_keys = ON;
WITH RECURSIVE seq(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM seq WHERE i<1000)
INSERT INTO LedgerEntry(id,account_id,category_id,booked_on,amount_kopecks,note)
SELECT i,1,CASE WHEN i<=200 THEN 3 WHEN i<=700 THEN 1 ELSE 2 END,
       printf('2026-12-%02d',1+(i-1)%28),
       CASE WHEN i<=200 THEN 100000 WHEN i<=700 THEN 20000 ELSE 10000 END,
       CASE WHEN i=1 THEN 'test7' ELSE 'test0' END FROM seq;
SELECT count(*),sum(note='test7') FROM LedgerEntry;
SELECT category_id,count(*),sum(amount_kopecks)/100 FROM LedgerEntry GROUP BY category_id;
PRAGMA foreign_key_check;
