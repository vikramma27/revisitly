export type ResourceKind = 'link' | 'pdf' | 'spreadsheet' | 'file';
export type ResourceStatus = 'unread' | 'reading' | 'done';

export type Resource = {
  id: string;
  title: string;
  url?: string;
  kind: ResourceKind;
  status: ResourceStatus;
  note?: string;
  tags: string[];
  createdAt: string;
  updatedAt: string;
  nextReviewAt?: string;
  /** true when this record has local changes not yet pushed to the remote */
  dirty?: boolean;
  /** monotonically increasing revision assigned when a change is accepted remotely */
  revision?: number;
};

export type Topic = {
  id: string;
  title: string;
  description?: string;
  color: string;
  resources: Resource[];
  createdAt: string;
  updatedAt?: string;
  dirty?: boolean;
  revision?: number;
  /** tombstone for deterministic delete propagation */
  deleted?: boolean;
};

export type Library = {
  schemaVersion: 1;
  updatedAt: string;
  topics: Topic[];
  /** ISO timestamp of the last successful sync with the remote, if ever */
  lastSyncedAt?: string;
  /** remote revision of the whole library; null when never synced */
  remoteRevision?: number | null;
};

export type SyncStatus =
  | 'offline'      // no remote configured or not signed in — local only
  | 'idle'         // connected, nothing pending
  | 'pending'      // connected, local changes waiting to push
  | 'syncing'
  | 'error';       // last attempt failed; retried with backoff

export type Conflict = {
  kind: 'topic' | 'resource';
  id: string;
  field: string;
  local: string;
  remote: string;
  detectedAt: string;
};

export type SyncState = {
  status: SyncStatus;
  lastError?: string;
  lastSyncedAt?: string;
  pendingCount: number;
  conflicts: Conflict[];
  attempts: number;
  nextRetryAt?: string;
};

