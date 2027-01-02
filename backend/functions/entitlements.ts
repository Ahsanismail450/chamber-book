// Edge Function / Express Route Stub: Auth Check & Entitlements
// Reads all secrets from environment variables (never hardcode keys).

export interface EntitlementResponse {
  userId: string;
  planCode: 'FREE' | 'PRO_MONTHLY' | 'PRO_ANNUAL' | 'CHAMBER_MONTHLY' | 'CHAMBER_ANNUAL';
  status: 'ACTIVE' | 'EXPIRED' | 'CANCELLED' | 'GRACE';
  seatLimit: number;
  caseLimit: number | null;
  endsAt: string | null;
  offlineGraceDays: number;
}

export async function verifyBearerToken(authHeader: string | null): Promise<{ uid: string; email: string } | null> {
  if (!authHeader?.startsWith('Bearer ')) return null;
  const token = authHeader.slice('Bearer '.length).trim();
  if (!token) return null;
  // TODO: Verify JWT via Firebase Admin SDK or Supabase Auth getUser(token)
  // using process.env.FIREBASE_SERVICE_ACCOUNT_JSON or process.env.SUPABASE_SERVICE_ROLE_KEY.
  throw new Error('Wire JWT verification with your configured identity provider.');
}

export async function handleGetEntitlements(req: Request): Promise<Response> {
  const user = await verifyBearerToken(req.headers.get('authorization'));
  if (!user) return Response.json({ error: 'Unauthorized' }, { status: 401 });

  // TODO: Query public.subscriptions where scope_id = user.uid
  const payload: EntitlementResponse = {
    userId: user.uid,
    planCode: 'FREE',
    status: 'ACTIVE',
    seatLimit: 1,
    caseLimit: 25,
    endsAt: null,
    offlineGraceDays: 7,
  };
  return Response.json(payload);
}
