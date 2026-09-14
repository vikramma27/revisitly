import * as SQLite from 'expo-sqlite';

let dbPromise: ReturnType<typeof SQLite.openDatabaseAsync> | undefined;

export async function getDb() {
  dbPromise ??= SQLite.openDatabaseAsync('revisitly.db');
  const db = await dbPromise;
  await db.execAsync(`CREATE TABLE IF NOT EXISTS kv (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL);`);
  return db;
}

export async function localGet<T>(key: string): Promise<T | null> {
  const db = await getDb();
  const row = await db.getFirstAsync<{ value: string }>('SELECT value FROM kv WHERE key = ?', key);
  return row ? JSON.parse(row.value) as T : null;
}

export async function localSet<T>(key: string, value: T) {
  const db = await getDb();
  await db.runAsync('INSERT OR REPLACE INTO kv (key, value) VALUES (?, ?)', key, JSON.stringify(value));
}
