// Edge Function / Express Route Stub: Incremental Offline-First Sync (PULL / PUSH)
// Preserves case_uuid and verification_state across devices.
import { verifyBearerToken } from './entitlements';

export interface SyncCaseRecord {
  caseNo: string;
  districtId: number;
  caseUuid: string;
  titleEn: string;
  titleUr: string;
  status: string;
  nextDateIso: string | null;
  verificationState: 'VERIFIED' | 'SYNCED' | 'NEEDS_VERIFICATION';
  updatedAt: string;
  deletedAt: string | null;
}

export async function handleSyncPull(req: Request): Promise<Response> {
  const user = await verifyBearerToken(req.headers.get('authorization'));
  if (!user) return Response.json({ error: 'Unauthorized' }, { status: 401 });

  const url = new URL(req.url);
  const since = url.searchParams.get('since') ?? '1970-01-01T00:00:00.000Z';

  // TODO: SELECT * FROM public.cases WHERE owner_id = user.uid AND updated_at > since ORDER BY updated_at ASC LIMIT 200
  return Response.json({
    cursor: new Date().toISOString(),
    since,
    cases: [] as SyncCaseRecord[],
  });
}

export async function handleSyncPush(req: Request): Promise<Response> {
  const user = await verifyBearerToken(req.headers.get('authorization'));
  if (!user) return Response.json({ error: 'Unauthorized' }, { status: 401 });

  const body = await req.json() as { cases?: SyncCaseRecord[] };
  const incoming = Array.isArray(body.cases) ? body.cases : [];

  // TODO: Upsert each record keyed on (owner_id, district_id, case_no) using last-write-wins
  // on updated_at, always preserving non-empty case_uuid and client-owned verification_state.
  return Response.json({
    accepted: incoming.length,
    serverTimestamp: new Date().toISOString(),
  });
}
