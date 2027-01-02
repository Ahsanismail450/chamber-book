# ChamberBook Backend Setup Guide

ChamberBook uses an **offline-first local-first** architecture:
- **On-device authority for speed:** Room/SQLite (`wakeel_diary.db`, v5) stores all cases, hearings, disposals, manual dates, and sync cursors locally.
- **Active live cloud backend (Firebase Firestore + Auth):** Already provisioned and wired directly into the Android app via Google Sign-In (`CredentialManager`) and named Firestore database `ai-studio-android-chamberb-31fc4d02-bf33-4abb-b103-18d34660c40a`.
- **Optional PostgreSQL / Supabase starter (`/backend`):** Included for teams that later migrate to Postgres/Edge Functions.

## Live Firebase Security Model
- Auth provider: **Google Sign-In only** (`GetSignInWithGoogleOption` / `GetGoogleIdOption`). Anonymous and email/password auth are disabled.
- Initial Admin: `ahsanismail675@gmail.com` (verified via `request.auth.token.email_verified == true` or `admins/{uid}`).
- Collections (`firestore.rules` + `firebase-blueprint.json`):
  - `users/{uid}` (+ `cases/{caseId}` + `hearings/{hearingId}` subcollections)
  - `chambers/{chamberId}` (+ `members/{memberUid}`)
  - `subscriptions/{scopeId}` (**admin/server write only**)
  - `payment_requests/{requestId}` (users create `PENDING` only; admins approve/reject atomically)
  - `admins/{uid}`

## Subscription Tiers (Direct Manual Billing)
| Plan | Target | Price | Limits |
|---|---|---|---|
| **Free (Diary Starter)** | Juniors & trial users | PKR 0 | Up to 25 active cases, 1 seat |
| **Advocate Pro** | Solo practitioners | PKR 1,499/mo or PKR 11,999/yr | Unlimited cases, clash alerts, 1 seat |
| **Chamber Pack** | Small chambers | PKR 4,999/mo or PKR 39,999/yr | Unlimited cases, up to 5 seats |

Higher plans show a **"Contact Support for Demo / Upgrade"** CTA (WhatsApp / Email) plus a manual payment proof submission form (`JazzCash`, `Easypaisa`, `Raast`, `Bank Transfer`). Admins approve requests inside the in-app **Admin Dashboard**.

## Optional Postgres Backend Environment Variables
Configure these in your hosting environment (never commit secrets):
```env
DATABASE_URL=postgres://user:pass@host:5432/chamberbook
SUPABASE_URL=https://your-project.supabase.co
SUPABASE_SERVICE_ROLE_KEY=your-service-role-key
FIREBASE_SERVICE_ACCOUNT_JSON={"type":"service_account",...}
ADMIN_EMAIL=ahsanismail675@gmail.com
ALLOWED_ORIGINS=https://your-domain.example
```

## Deploying the Postgres Starter
1. Apply `backend/schema.sql` to your PostgreSQL or Supabase project.
2. Deploy the route handlers in `backend/functions/`:
   - `GET /me/entitlements` (`entitlements.ts`)
   - `POST /billing/requests` & `POST /admin/payments/:id/approve` (`billing-requests.ts`)
   - `GET /sync/pull?since=<iso>` & `POST /sync/push` (`sync.ts`)
3. Always recompute `amount_pkr` server-side from the canonical plan catalog and verify JWT signatures on every route.

## UUID Sync Boundary
- First-time case lookup requires manual CAPTCHA to resolve `case_uuid` (`casedetail/<uuid>`).
- Background/manual 24-hour refreshes only re-fetch saved UUIDs and preserve explicit `VERIFIED` vs `SYNCED` vs `NEEDS_VERIFICATION` states.
