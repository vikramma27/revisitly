import { Platform } from 'react-native';

/**
 * Key-value persistence with a platform split:
 * - Android (and other native): Expo SQLite — durable across restarts.
 * - Web: localStorage — avoids the expo-sqlite web worker, which is not
 *   reliably emitted by Metro's static export (the "Worker chunk not found"
 *   error) and would break Vercel deployments.
 *
 * Both implementations satisfy the same async API, so callers never care.
 */

interface KvStore {
  get<T>(key: string): Promise<T | null>;
  set<T>(key: string, value: T): Promise<void>;
}

let store: KvStore | null = null;

function webStore(): KvStore {
  const prefix = 'revisitly:';
  return {
    async get<T>(key: string) {
      try {
        const raw = globalThis.localStorage?.getItem(prefix + key);
        return raw ? (JSON.parse(raw) as T) : null;
      } catch {
        return null;
      }
    },
    async set<T>(key: string, value: T) {
      try {
        globalThis.localStorage?.setItem(prefix + key, JSON.stringify(value));
      } catch {
        // Storage full or unavailable (private mode) — fail quietly but never crash the app.
      }
    },
  };
}

async function getStore(): Promise<KvStore> {
  if (store) return store;
  if (Platform.OS === 'web') {
    store = webStore();
    return store;
  }
  // Required lazily so the web bundle never initializes the SQLite worker.
  const SQLite: typeof import('expo-sqlite') = require('expo-sqlite');
  const db = await SQLite.openDatabaseAsync('revisitly.db');
  await db.execAsync(`CREATE TABLE IF NOT EXISTS kv (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL);`);
  store = {
    async get<T>(key: string) {
      const row = await db.getFirstAsync<{ value: string }>('SELECT value FROM kv WHERE key = ?', key);
      return row ? (JSON.parse(row.value) as T) : null;
    },
    async set<T>(key: string, value: T) {
      await db.runAsync('INSERT OR REPLACE INTO kv (key, value) VALUES (?, ?)', key, JSON.stringify(value));
    },
  };
  return store;
}

export async function localGet<T>(key: string): Promise<T | null> {
  return (await getStore()).get<T>(key);
}

export async function localSet<T>(key: string, value: T): Promise<void> {
  const s = await getStore();
  await s.set(key, value);
}

