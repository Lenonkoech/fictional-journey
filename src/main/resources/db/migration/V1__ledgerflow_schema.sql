create table accounts (
  id uuid primary key,
  name varchar(100) not null,
  account_type varchar(40) not null,
  currency varchar(3) not null,
  balance numeric(38, 8) not null,
  status varchar(40) not null,
  overdraft_limit numeric(38, 8) not null,
  created_at timestamp with time zone not null,
  updated_at timestamp with time zone
);

create table ledger_transactions (
  id uuid primary key,
  reference varchar(255) not null,
  status varchar(40) not null,
  reversal_of uuid references ledger_transactions(id),
  created_at timestamp with time zone not null,
  updated_at timestamp with time zone
);

create table ledger_entries (
  id uuid primary key,
  ledger_transaction_id uuid not null references ledger_transactions(id),
  account_id uuid not null references accounts(id),
  entry_type varchar(10) not null,
  currency varchar(3) not null,
  amount numeric(38, 8) not null check (amount > 0),
  description text,
  created_at timestamp with time zone not null,
  updated_at timestamp with time zone
);

create index ledger_entries_transaction_idx on ledger_entries(ledger_transaction_id);
create index ledger_entries_account_idx on ledger_entries(account_id);

create table transfers (
  id uuid primary key,
  idempotency_key varchar(100) not null unique,
  source_account_id uuid not null,
  destination_account_id uuid not null,
  currency varchar(3) not null,
  amount numeric(38, 8) not null check (amount > 0),
  status varchar(40) not null,
  ledger_transaction_id uuid references ledger_transactions(id),
  failure_reason text,
  created_at timestamp with time zone not null,
  updated_at timestamp with time zone
);

create index transfers_source_account_idx on transfers(source_account_id);
create index transfers_destination_account_idx on transfers(destination_account_id);

create table outbox_events (
  id uuid primary key,
  event_type varchar(120) not null,
  aggregate_id uuid not null,
  payload jsonb not null,
  created_at timestamp with time zone not null,
  published_at timestamp with time zone
);

create index outbox_events_unpublished_idx on outbox_events(created_at)
  where published_at is null;
