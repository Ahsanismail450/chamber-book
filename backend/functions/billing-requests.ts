// Edge Function / Express Route Stub: Manual Billing Requests & Admin Approval
import { verifyBearerToken } from './entitlements';

const ALLOWED_PLANS = new Set(['PRO_MONTHLY', 'PRO_ANNUAL', 'CHAMBER_MONTHLY', 'CHAMBER_ANNUAL']);
const ALLOWED_METHODS = new Set(['JAZZCASH', 'EASYPAISA', 'RAAST', 'BANK_TRANSFER']);

export async function handleCreatePaymentRequest(req: Request): Promise<Response> {
  const user = await verifyBearerToken(req.headers.get('authorization'));
  if (!user) return Response.json({ error: 'Unauthorized' }, { status: 401 });

  const body = await req.json() as Record<string, unknown>;
  const planCode = String(body.planCode ?? '');
  const method = String(body.method ?? '');
  const referenceNo = String(body.referenceNo ?? '').trim();

  if (!ALLOWED_PLANS.has(planCode)) {
    return Response.json({ error: 'Invalid planCode' }, { status: 400 });
  }
  if (!ALLOWED_METHODS.has(method)) {
    return Response.json({ error: 'Invalid payment method' }, { status: 400 });
  }
  if (referenceNo.length < 3) {
    return Response.json({ error: 'Reference number is required' }, { status: 400 });
  }

  // TODO: Insert row into public.payment_requests with status = 'PENDING'
  // and server-computed amount_pkr (never trust client-sent amount!).
  return Response.json({ ok: true, status: 'PENDING', planCode, method, referenceNo }, { status: 201 });
}

export async function handleAdminApprovePayment(req: Request, requestId: string): Promise<Response> {
  const user = await verifyBearerToken(req.headers.get('authorization'));
  if (!user) return Response.json({ error: 'Unauthorized' }, { status: 401 });

  const adminEmail = (process.env.ADMIN_EMAIL ?? '').toLowerCase();
  if (!adminEmail || user.email.toLowerCase() !== adminEmail) {
    return Response.json({ error: 'Forbidden' }, { status: 403 });
  }

  // TODO: Run atomic DB transaction:
  // 1) UPDATE payment_requests SET status = 'APPROVED', reviewed_by = user.email, reviewed_at = now() WHERE id = requestId
  // 2) UPSERT subscriptions (scope_id, plan_code, status = 'ACTIVE', seat_limit, starts_at, ends_at, provider = 'DIRECT_MANUAL')
  return Response.json({ ok: true, requestId, status: 'APPROVED' });
}
