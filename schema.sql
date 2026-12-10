-- Домашняя бухгалтерия, вариант 6. Выполнить один раз в новой базе SQLite.
PRAGMA foreign_keys = ON;
BEGIN TRANSACTION;

CREATE TABLE Account (
    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 80),
    kind TEXT NOT NULL CHECK (kind IN ('CARD', 'CASH')),
    opening_kopecks INTEGER NOT NULL CHECK (typeof(opening_kopecks)='integer')
);
CREATE TABLE Category (
    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 80),
    kind TEXT NOT NULL CHECK (kind IN ('I', 'E'))
);
CREATE UNIQUE INDEX ux_category ON Category(kind, name);
CREATE TABLE LedgerEntry (
    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    account_id INTEGER NOT NULL REFERENCES Account(id) ON DELETE RESTRICT,
    category_id INTEGER NOT NULL REFERENCES Category(id) ON DELETE RESTRICT,
    booked_on TEXT NOT NULL CHECK (length(booked_on)=10 AND
        date(booked_on,'+0 days') IS booked_on),
    amount_kopecks INTEGER NOT NULL CHECK (
        typeof(amount_kopecks)='integer' AND amount_kopecks>0),
    note TEXT CHECK (length(note)<=250)
);
CREATE INDEX ix_entry_date ON LedgerEntry(booked_on);
CREATE INDEX ix_entry_account ON LedgerEntry(account_id);
CREATE INDEX ix_entry_category ON LedgerEntry(category_id);
CREATE TABLE Budget (
    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    category_id INTEGER NOT NULL REFERENCES Category(id) ON DELETE RESTRICT,
    period TEXT NOT NULL CHECK (length(period)=7 AND
        date(period || '-01','+0 days') IS (period || '-01')),
    limit_kopecks INTEGER NOT NULL CHECK (
        typeof(limit_kopecks)='integer' AND limit_kopecks>0)
);
CREATE UNIQUE INDEX ux_budget ON Budget(category_id, period);

CREATE TRIGGER budget_insert BEFORE INSERT ON Budget
WHEN (SELECT kind FROM Category WHERE id=NEW.category_id) <> 'E'
BEGIN SELECT RAISE(ABORT,'Бюджет допустим только для расходов'); END;
CREATE TRIGGER budget_update BEFORE UPDATE OF category_id ON Budget
WHEN (SELECT kind FROM Category WHERE id=NEW.category_id) <> 'E'
BEGIN SELECT RAISE(ABORT,'Бюджет допустим только для расходов'); END;
CREATE TRIGGER category_kind BEFORE UPDATE OF kind ON Category
WHEN NEW.kind<>OLD.kind AND (
    EXISTS(SELECT 1 FROM LedgerEntry WHERE category_id=OLD.id)
    OR EXISTS(SELECT 1 FROM Budget WHERE category_id=OLD.id))
BEGIN SELECT RAISE(ABORT,'Категория уже используется'); END;
    INSERT INTO Account (name, kind, opening_kopecks) VALUES
        ('Карта', 'CARD', 500000),
        ('Наличные', 'CASH', 0),
        ('Резерв', 'CARD', 0),
        ('Поездки', 'CARD', 0),
        ('Кошелёк', 'CASH', 0),
        ('Учёба', 'CARD', 0),
        ('Спорт', 'CARD', 0),
        ('Покупки', 'CARD', 0),
        ('Конверт', 'CASH', 0),
        ('Отпуск', 'CARD', 0);
    INSERT INTO Category (name, kind) VALUES
        ('Зарплата', 'I'),
        ('Стипендия', 'I'),
        ('Продукты', 'E'),
        ('Транспорт', 'E'),
        ('Учёба', 'E'),
        ('Связь', 'E'),
        ('Одежда', 'E'),
        ('Спорт', 'E'),
        ('Досуг', 'E'),
        ('Книги', 'E');
    INSERT INTO LedgerEntry (account_id, category_id, booked_on, amount_kopecks, note) VALUES
        (1, 1, '2026-12-01', 200000, NULL),
        (1, 3, '2026-12-02', 65000, 'Хлеб и продукты'),
        (1, 4, '2026-12-03', 35000, 'Проезд'),
        (3, 4, '2026-11-20', 1000, NULL),
        (4, 5, '2026-11-20', 2000, NULL),
        (5, 6, '2026-11-20', 3000, NULL),
        (6, 7, '2026-11-20', 4000, NULL),
        (7, 8, '2026-11-20', 5000, NULL),
        (8, 9, '2026-11-20', 6000, NULL),
        (9, 4, '2026-11-20', 7000, NULL);
    INSERT INTO Budget (category_id, period, limit_kopecks) VALUES
        (3, '2026-12', 300000),
        (3, '2026-11', 100000),
        (4, '2026-11', 100000),
        (5, '2026-11', 100000),
        (6, '2026-11', 100000),
        (7, '2026-11', 100000),
        (8, '2026-11', 100000),
        (9, '2026-11', 100000),
        (10, '2026-11', 100000),
        (3, '2026-10', 100000);

PRAGMA user_version=1;
COMMIT;

-- Итог в копейках: баланс карты и остаток бюджета на продукты.
SELECT
    (SELECT a.opening_kopecks + COALESCE(SUM(CASE c.kind
        WHEN 'I' THEN e.amount_kopecks ELSE -e.amount_kopecks END),0)
     FROM Account a LEFT JOIN LedgerEntry e ON e.account_id=a.id
     LEFT JOIN Category c ON c.id=e.category_id WHERE a.id=1
     GROUP BY a.id) AS balance_kopecks,
    (SELECT b.limit_kopecks - COALESCE(SUM(e.amount_kopecks),0)
     FROM Budget b LEFT JOIN LedgerEntry e ON e.category_id=b.category_id
        AND e.booked_on >= '2026-12-01' AND e.booked_on < '2027-01-01'
     WHERE b.category_id=3 AND b.period='2026-12'
     GROUP BY b.id) AS remaining_kopecks;
