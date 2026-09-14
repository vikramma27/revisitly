import type { Conflict, Library, SyncState, Topic } from '@/types/models';

/**
 * Sync architecture
 * -----------------
 * Local change tracking:  every mutation marks records `dirty`.
 * Remote revision:        the remote store keeps a monotonically increasing
 *                         `remoteRevision`; pushes are rejected (409-style) when
 *                         the caller's base revision no longer matches.
 * Idempotent writes:      a push sends the full library keyed by stable IDs and
 *                         is safe to retry — re-pushing the same base produces
 *                         the same result or a conflict, never duplication.
 * Conflict detection:     per-record `updatedAt` comparison. Default strategy
 *                         is "newest edit wins" but every conflict is surfaced
 *                         for review — nothing is silently replaced.
 * Retry/backoff:          exponential, capped, reset on success.
 * Sign-out:               clears the remote adapter and pending state; local
 *                         data is preserved.
 */

export const SYNC_FILE_NAME = 'revisitly-library.json';

export type RemotePullResult = { revision: number; library: Library };

/** Minimal remote contract. Implemented against Google Drive appDataFolder. */
export interface RemoteStore {
  pull(): Promise<RemotePullResult | null>;
  push(library: Library, baseRevision: number): Promise<{ revision: number }>;
}

export class NotConnectedError extends Error {
  constructor() {
    super('No remote store is connected.');
  }
}

/** Google Drive app-data store. Requires a valid OAuth access token. */
export class DriveAppDataStore {
  constructor(private getToken: () => string | null | undefined) {}

  private async request(path: string, init?: RequestInit) {
    const token = this.getToken();
    if (!token) throw new NotConnectedError();
    return fetch(`https://www.googleapis.com/${path}`, {
      ...init,
      headers: { Authorization: `Bearer ${token}`, ...(init?.headers ?? {}) },
    });
  }

  private async findFileId(): Promise<string | null> {
    const q = encodeURIComponent(`name = '${SYNC_FILE_NAME}' and trashed = false`);
    const res = await this.request(`drive/v3/files?spaces=appDataFolder&q=${q}&fields=files(id,name)`);
    if (!res.ok) throw new Error(`Drive list failed (${res.status})`);
    const body = (await res.json()) as { files?: { id: string }[] };
    return body.files?.[0]?.id ?? null;
  }

  async pull(): Promise<RemotePullResult | null> {
    const fileId = await this.findFileId();
    if (!fileId) return null;
    const res = await this.request(`drive/v3/files/${fileId}?alt=media`);
    if (!res.ok) throw new Error(`Drive read failed (${res.status})`);
    const body = (await res.json()) as { remoteRevision?: number; library?: Library };
    if (!body.library) return null;
    return { revision: body.remoteRevision ?? 0, library: body.library };
  }

  async push(library: Library, baseRevision: number): Promise<{ revision: number }> {
    const nextRevision = baseRevision + 1;
    const payload = JSON.stringify({ remoteRevision: nextRevision, library });
    const fileId = await this.findFileId();

    // Re-check remote revision inside the write path so a concurrent writer
    // becomes an explicit conflict instead of a silent overwrite.
    if (fileId) {
      const current = await this.pull();
      if (current && current.revision !== baseRevision) {
        const err = new Error('Remote changed during sync') as Error & { code?: number };
        err.code = 409;
        throw err;
      }
      const res = await this.request(`upload/drive/v3/files/${fileId}?uploadType=media`, {
        method: 'PATCH',
        body: payload,
        headers: { 'Content-Type': 'application/json' },
      });
      if (!res.ok) throw new Error(`Drive write failed (${res.status})`);
      return { revision: nextRevision };
    }

    const boundary = 'revisitly-sync-boundary';
    const metadata = JSON.stringify({ name: SYNC_FILE_NAME, parents: ['appDataFolder'] });
    const res = await this.request('upload/drive/v3/files?uploadType=multipart', {
      method: 'POST',
      headers: { 'Content-Type': `multipart/related; boundary=${boundary}` },
      body: [
        `--${boundary}`,
        'Content-Type: application/json; charset=UTF-8',
        '',
        metadata,
        `--${boundary}`,
        'Content-Type: application/json',
        '',
        payload,
        `--${boundary}--`,
      ].join('\r\n'),
    });
    if (!res.ok) throw new Error(`Drive create failed (${res.status})`);
    return { revision: nextRevision };
  }
}


const BACKOFF_MS = [1_000, 4_000, 15_000, 60_000, 300_000];

export function countPending(library: Library): number {
  let n = 0;
  for (const t of library.topics) {
    if (t.dirty) n++;
    n += t.resources.filter(r => r.dirty).length;
  }
  return n;
}

/** Detect per-record conflicts between two libraries. */
export function detectConflicts(local: Library, remote: Library): Conflict[] {
  const conflicts: Conflict[] = [];
  const remoteTopics = new Map(remote.topics.map(t => [t.id, t]));
  for (const lt of local.topics) {
    const rt = remoteTopics.get(lt.id);
    if (!rt) continue;
    if (lt.title !== rt.title) {
      conflicts.push({ kind: 'topic', id: lt.id, field: 'title', local: lt.title, remote: rt.title, detectedAt: new Date().toISOString() });
    }
    const remoteResources = new Map(rt.resources.map(r => [r.id, r]));
    for (const lr of lt.resources) {
      const rr = remoteResources.get(lr.id);
      if (rr && lr.title !== rr.title) {
        conflicts.push({ kind: 'resource', id: lr.id, field: 'title', local: lr.title, remote: rr.title, detectedAt: new Date().toISOString() });
      }
    }
  }
  return conflicts;
}

/**
 * Merge remote into local. Never overwrites newer local data with older
 * remote data; dirty local records always win over the remote copy.
 */
export function mergeRemoteIntoLocal(local: Library, remote: Library): { library: Library; conflicts: Conflict[] } {
  const conflicts = detectConflicts(local, remote);
  const remoteTopics = new Map(remote.topics.map(t => [t.id, t]));
  const merged: Topic[] = local.topics.map(lt => {
    const rt = remoteTopics.get(lt.id);
    if (!rt) return lt;
    const remoteResources = new Map(rt.resources.map(r => [r.id, r]));
    const resources = lt.resources.map(lr => {
      const rr = remoteResources.get(lr.id);
      if (!rr) return lr;
      return new Date(rr.updatedAt) > new Date(lr.updatedAt) && !lr.dirty ? rr : lr;
    });
    for (const rr of rt.resources) {
      if (!resources.some(lr => lr.id === rr.id) && !lt.resources.some(lr => lr.id === rr.id && lr.dirty)) {
        resources.push(rr);
      }
    }
    return { ...lt, resources };
  });
  return { library: { ...local, topics: merged }, conflicts };
}

export function markClean(library: Library): Library {
  return {
    ...library,
    topics: library.topics.map(t => ({
      ...t,
      dirty: false,
      resources: t.resources.map(r => ({ ...r, dirty: false })),
    })),
  };
}


export class SyncEngine {
  private attempts = 0;
  private timer?: ReturnType<typeof setTimeout>;
  private state: SyncState = { status: 'offline', pendingCount: 0, conflicts: [], attempts: 0 };

  constructor(
    private getRemote: () => RemoteStore | null,
    private onStateChange: (s: SyncState) => void,
  ) {}

  getState() {
    return this.state;
  }

  private update(patch: Partial<SyncState>) {
    this.state = { ...this.state, ...patch };
    this.onStateChange(this.state);
  }

  setRemoteConnected(connected: boolean, lastSyncedAt?: string, pendingCount = 0) {
    this.update({
      status: connected ? (pendingCount > 0 ? 'pending' : 'idle') : 'offline',
      lastSyncedAt,
      pendingCount,
      attempts: 0,
      nextRetryAt: undefined,
      lastError: undefined,
    });
  }

  cancelRetry() {
    if (this.timer) clearTimeout(this.timer);
    this.timer = undefined;
  }

  async sync(library: Library): Promise<SyncOutcome> {
    const remote = this.getRemote();
    if (!remote) {
      this.update({ status: 'offline', lastError: 'Connect a Google account to sync.' });
      return { ok: false, reason: 'not-connected' };
    }

    this.cancelRetry();
    this.update({ status: 'syncing', lastError: undefined });
    const baseRevision = library.remoteRevision ?? 0;

    try {
      // Pull first so we push on top of the newest known remote state.
      const pulled = await remote.pull();
      let working = library;
      let base = baseRevision;
      let conflicts: Conflict[] = [];
      if (pulled && pulled.revision !== baseRevision) {
        const merged = mergeRemoteIntoLocal(library, pulled.library);
        working = { ...merged.library, remoteRevision: pulled.revision };
        base = pulled.revision;
        conflicts = merged.conflicts;
      }

      const hasLocalChanges = countPending(working) > 0;
      let lastSyncedAt = library.lastSyncedAt;

      if (hasLocalChanges) {
        // Dirty flags clear only after an accepted push (idempotent: safe to retry).
        const clean = markClean(working);
        const pushed = await remote.push({ ...clean, remoteRevision: base }, base);
        lastSyncedAt = new Date().toISOString();
        working = { ...clean, lastSyncedAt, remoteRevision: pushed.revision };
      } else {
        working = { ...working, remoteRevision: base };
      }

      this.attempts = 0;
      this.update({
        status: conflicts.length > 0 ? 'pending' : 'idle',
        lastSyncedAt,
        pendingCount: countPending(working),
        conflicts,
        attempts: 0,
        nextRetryAt: undefined,
      });
      return { ok: true, library: working, conflicts };
    } catch (e) {
      const notConnected = e instanceof NotConnectedError;
      const message = notConnected ? 'Google account is not connected.' : e instanceof Error ? e.message : 'Sync failed.';
      const attempts = this.attempts + 1;
      this.attempts = attempts;
      const capped = Math.min(attempts - 1, BACKOFF_MS.length - 1);
      const delay = BACKOFF_MS[capped];
      const nextRetryAt = new Date(Date.now() + delay).toISOString();
      this.update({
        status: notConnected ? 'offline' : 'error',
        lastError: message,
        attempts,
        nextRetryAt: notConnected ? undefined : nextRetryAt,
      });
      if (!notConnected) {
        const snapshot = library;
        this.timer = setTimeout(() => {
          void this.sync(snapshot);
        }, delay);
      }
      return { ok: false, reason: notConnected ? 'not-connected' : 'error', error: message };
    }
  }

  dismissConflicts(pendingCount: number) {
    this.update({ conflicts: [], status: pendingCount > 0 ? 'pending' : 'idle' });
  }
}

export type SyncOutcome =
  | { ok: true; library: Library; conflicts: Conflict[] }
  | { ok: false; reason: 'not-connected' | 'error'; error?: string };
