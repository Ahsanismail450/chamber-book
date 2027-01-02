-- ChamberBook Backend Starter Schema (PostgreSQL / Supabase compatible)
-- Enforces tenant isolation via Row-Level Security (RLS).

create extension if not exists "pgcrypto";

-- 1. Advocate Users
create table if not exists public.users (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null unique,
  display_name text not null,
  lawyer_name text not null default '',
  bar_council_no text not null default '',
  chamber_id uuid,
  chamber_name text not null default '',
  city text not null default '',
  phone text not null default '',
  language text not null default 'en' check (language in ('en', 'ur')),
  role text not null default 'OWNER' check (role in ('OWNER', 'ASSOCIATE', 'CLERK')),
  is_admin boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 2. Chambers (multi-seat tenancy for Chamber Pack up to 5 seats)
create table if not exists public.chambers (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references public.users(id) on delete cascade,
  name text not null,
  city text not null default '',
  seat_limit int not null default 5 check (seat_limit between 1 and 25),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.chamber_members (
  chamber_id uuid not null references public.chambers(id) on delete cascade,
  user_id uuid not null references public.users(id) on delete cascade,
  role text not null check (role in ('OWNER', 'ASSOCIATE', 'CLERK')),
  status text not null default 'ACTIVE' check (status in ('ACTIVE', 'INVITED', 'REMOVED')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key (chamber_id, user_id)
);

-- 3. Authoritative Subscriptions (server/admin write only)
create table if not exists public.subscriptions (
  scope_id uuid primary key references public.users(id) on delete cascade,
  chamber_id uuid references public.chambers(id) on delete set null,
  plan_code text not null default 'FREE' check (
    plan_code in ('FREE', 'PRO_MONTHLY', 'PRO_ANNUAL', 'CHAMBER_MONTHLY', 'CHAMBER_ANNUAL')
  ),
  status text not null default 'ACTIVE' check (
    status in ('ACTIVE', 'EXPIRED', 'CANCELLED', 'GRACE')
  ),
  seat_limit int not null default 1 check (seat_limit between 1 and 50),
  starts_at timestamptz,
  ends_at timestamptz,
  provider text not null default 'FREE_DEFAULT' check (
    provider in ('DIRECT_MANUAL', 'ADMIN_GRANT', 'FREE_DEFAULT')
  ),
  updated_by text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 4. Manual Payment / Upgrade Requests (JazzCash, Easypaisa, Raast, Bank Transfer)
create table if not exists public.payment_requests (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.users(id) on delete cascade,
  user_email text not null,
  user_name text not null,
  chamber_id uuid references public.chambers(id) on delete set null,
  plan_code text not null check (
    plan_code in ('PRO_MONTHLY', 'PRO_ANNUAL', 'CHAMBER_MONTHLY', 'CHAMBER_ANNUAL')
  ),
  amount_pkr int not null check (amount_pkr > 0),
  method text not null check (method in ('JAZZCASH', 'EASYPAISA', 'RAAST', 'BANK_TRANSFER')),
  reference_no text not null check (char_length(reference_no) >= 3),
  proof_note text not null default '',
  status text not null default 'PENDING' check (status in ('PENDING', 'APPROVED', 'REJECTED')),
  review_note text not null default '',
  reviewed_by text not null default '',
  reviewed_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 5. Synced Cases (preserves case_uuid & verification_state)
create table if not exists public.cases (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references public.users(id) on delete cascade,
  chamber_id uuid references public.chambers(id) on delete set null,
  case_no text not null,
  district_id int not null,
  district_name text not null default '',
  case_uuid text not null default '',
  title_en text not null,
  title_ur text not null default '',
  status text not null default 'Pending',
  category text not null default '',
  fir_no text not null default '',
  fir_year text not null default '',
  police_station text not null default '',
  offence text not null default '',
  court_name text not null default '',
  judge_name text not null default '',
  stage text not null default '',
  next_date_iso text not null default '',
  verification_state text not null default 'NEEDS_VERIFICATION' check (
    verification_state in ('VERIFIED', 'SYNCED', 'NEEDS_VERIFICATION')
  ),
  last_checked_at timestamptz,
  verified_at timestamptz,
  verified_date_iso text not null default '',
  client_name text not null default '',
  client_phone text not null default '',
  my_side text not null default '',
  notes text not null default '',
  fee_note text not null default '',
  tag text not null default '',
  archived boolean not null default false,
  deleted_at timestamptz,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  unique (owner_id, district_id, case_no)
);

-- 6. Hearings
create table if not exists public.hearings (
  id uuid primary key default gen_random_uuid(),
  case_id uuid not null references public.cases(id) on delete cascade,
  owner_id uuid not null references public.users(id) on delete cascade,
  sr_no int not null,
  date_iso text not null,
  judge_name text not null default '',
  stage text not null,
  short_order text not null default '',
  is_clash boolean not null default false,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  unique (case_id, sr_no, date_iso)
);

-- Indexes for incremental cursor sync
create index if not exists idx_cases_owner_updated on public.cases(owner_id, updated_at desc);
create index if not exists idx_payment_requests_status on public.payment_requests(status, created_at desc);

-- Enable RLS
alter table public.users enable row level security;
alter table public.chambers enable row level security;
alter table public.chamber_members enable row level security;
alter table public.subscriptions enable row level security;
alter table public.payment_requests enable row level security;
alter table public.cases enable row level security;
alter table public.hearings enable row level security;

-- Helper: admin check
create or replace function public.is_admin()
returns boolean language sql stable security definer as $$
  select exists (
    select 1 from public.users where id = auth.uid() and is_admin = true
  );
$$;

-- RLS Policies
create policy "users_self_or_admin_read" on public.users
  for select using (id = auth.uid() or public.is_admin());
create policy "users_self_update" on public.users
  for update using (id = auth.uid()) with check (id = auth.uid() and is_admin = false);

create policy "subs_owner_or_admin_read" on public.subscriptions
  for select using (scope_id = auth.uid() or public.is_admin());
create policy "subs_admin_write" on public.subscriptions
  for all using (public.is_admin()) with check (public.is_admin());

create policy "payreq_owner_or_admin_read" on public.payment_requests
  for select using (user_id = auth.uid() or public.is_admin());
create policy "payreq_owner_insert_pending" on public.payment_requests
  for insert with check (user_id = auth.uid() and status = 'PENDING');
create policy "payreq_admin_update" on public.payment_requests
  for update using (public.is_admin()) with check (public.is_admin());

create policy "cases_owner_or_chamber_read" on public.cases
  for select using (
    owner_id = auth.uid()
    or public.is_admin()
    or (chamber_id is not null and exists (
      select 1 from public.chamber_members cm
      where cm.chamber_id = cases.chamber_id and cm.user_id = auth.uid() and cm.status = 'ACTIVE'
    ))
  );
create policy "cases_owner_write" on public.cases
  for all using (owner_id = auth.uid() or public.is_admin())
  with check (owner_id = auth.uid() or public.is_admin());

create policy "hearings_owner_write" on public.hearings
  for all using (owner_id = auth.uid() or public.is_admin())
  with check (owner_id = auth.uid() or public.is_admin());
