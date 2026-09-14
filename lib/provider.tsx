import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import * as SecureStore from 'expo-secure-store';
import { localGet, localSet } from './storage';
import { countPending, DriveAppDataStore, markClean, SyncEngine } from './sync-engine';
import type { Library, Resource, ResourceStatus, SyncState, Topic } from '@/types/models';

const KEY = 'library';
const ONBOARDING_KEY = 'onboarding-complete';
const TOKEN_KEY = 'google-access-token';
const EMAIL_KEY = 'google-email';

const seed: Library = {
  schemaVersion: 1,
  updatedAt: new Date().toISOString(),
  topics: [
    { id: 'welcome', title: 'Start here', description: 'A small space for things you want to remember.', color: '#2F6B52', createdAt: new Date().toISOString(), resources: [] },
  ],
};

type Ctx = {
  library: Library;
  loading: boolean;
  onboardingDone: boolean | null;
  completeOnboarding: () => void;
  syncState: SyncState;
  googleEmail: string | null;
  addTopic: (title: string, description?: string) => void;
  updateTopic: (topicId: string, patch: Partial<Pick<Topic, 'title' | 'description'>>) => void;
  deleteTopic: (topicId: string) => void;
  addResource: (topicId: string, input: Omit<Resource, 'id' | 'createdAt' | 'updatedAt'>) => void;
  updateResource: (topicId: string, resourceId: string, patch: Partial<Resource>) => void;
  updateResourceStatus: (topicId: string, resourceId: string, status: ResourceStatus) => void;
  deleteResource: (topicId: string, resourceId: string) => void;
  sync: () => Promise<void>;
  signInWithGoogle: (accessToken: string, email?: string) => Promise<void>;
  signOut: () => Promise<void>;
};

const Context = createContext<Ctx | null>(null);
const now = () => new Date().toISOString();
const uid = () => `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;

export function AppProvider({ children }: React.PropsWithChildren) {
  const [library, setLibrary] = useState<Library>(seed);
  const [loading, setLoading] = useState(true);
  const [onboardingDone, setOnboardingDone] = useState<boolean | null>(null);
  const [syncState, setSyncState] = useState<SyncState>({ status: 'offline', pendingCount: 0, conflicts: [], attempts: 0 });
  const [googleEmail, setGoogleEmail] = useState<string | null>(null);
  const tokenRef = useRef<string | null>(null);

  const engineRef = useRef<SyncEngine | null>(null);
  if (!engineRef.current) {
    engineRef.current = new SyncEngine(
      () => (tokenRef.current ? new DriveAppDataStore(() => tokenRef.current) : null),
      setSyncState,
    );
  }
  const engine = engineRef.current;

  // Hydrate local state
  useEffect(() => {
    (async () => {
      try {
        const [stored, onboarding, token, email] = await Promise.all([
          localGet<Library>(KEY),
          localGet<boolean>(ONBOARDING_KEY),
          SecureStore.getItemAsync(TOKEN_KEY).catch(() => null),
          SecureStore.getItemAsync(EMAIL_KEY).catch(() => null),
        ]);
        if (stored) setLibrary(stored);
        setOnboardingDone(!!onboarding);
        if (token) {
          tokenRef.current = token;
          setGoogleEmail(email ?? null);
          engine.setRemoteConnected(true, stored?.lastSyncedAt, countPending(stored ?? seed));
        }
      } finally {
        setLoading(false);
      }
    })();
  }, [engine]);

  // Persist local state
  useEffect(() => {
    if (!loading) void localSet(KEY, library);
  }, [library, loading]);

  const mutate = useCallback((fn: (x: Library) => Library) => {
    setLibrary(x => {
      const next = { ...fn(x), updatedAt: now() };
      setSyncState(s => (s.status === 'offline' ? s : { ...s, status: 'pending', pendingCount: countPending(next) }));
      return next;
    });
  }, []);

  const value = useMemo<Ctx>(() => ({
    library,
    loading,
    onboardingDone,
    completeOnboarding: () => { setOnboardingDone(true); void localSet(ONBOARDING_KEY, true); },
    syncState,
    googleEmail,
    addTopic: title => mutate(x => ({
      ...x,
      topics: [...x.topics, { id: uid(), title, color: ['#2F6B52', '#B8752A', '#6C5B8F', '#3B7187'][x.topics.length % 4], createdAt: now(), updatedAt: now(), dirty: true, resources: [] }],
    })),
    updateTopic: (topicId, patch) => mutate(x => ({
      ...x,
      topics: x.topics.map(t => (t.id === topicId ? { ...t, ...patch, updatedAt: now(), dirty: true } : t)),
    })),
    deleteTopic: topicId => mutate(x => ({ ...x, topics: x.topics.filter(t => t.id !== topicId) })),
    addResource: (topicId, input) => mutate(x => ({
      ...x,
      topics: x.topics.map(t =>
        t.id === topicId
          ? { ...t, updatedAt: now(), dirty: true, resources: [{ ...input, id: uid(), createdAt: now(), updatedAt: now(), dirty: true }, ...t.resources] }
          : t),
    })),
    updateResource: (topicId, resourceId, patch) => mutate(x => ({
      ...x,
      topics: x.topics.map(t =>
        t.id === topicId
          ? { ...t, updatedAt: now(), dirty: true, resources: t.resources.map(r => (r.id === resourceId ? { ...r, ...patch, updatedAt: now(), dirty: true } : r)) }
          : t),
    })),
    updateResourceStatus: (topicId, resourceId, status) => mutate(x => ({
      ...x,
      topics: x.topics.map(t =>
        t.id === topicId
          ? { ...t, updatedAt: now(), dirty: true, resources: t.resources.map(r => (r.id === resourceId ? { ...r, status, updatedAt: now(), dirty: true } : r)) }
          : t),
    })),
    deleteResource: (topicId, resourceId) => mutate(x => ({
      ...x,
      topics: x.topics.map(t => (t.id === topicId ? { ...t, updatedAt: now(), dirty: true, resources: t.resources.filter(r => r.id !== resourceId) } : t)),
    })),
    sync: async () => {
      const outcome = await engine.sync(library);
      if (outcome.ok) setLibrary(outcome.library);
    },
    signInWithGoogle: async (accessToken, email) => {
      tokenRef.current = accessToken;
      await SecureStore.setItemAsync(TOKEN_KEY, accessToken).catch(() => undefined);
      if (email) {
        setGoogleEmail(email);
        await SecureStore.setItemAsync(EMAIL_KEY, email).catch(() => undefined);
      }
      engine.setRemoteConnected(true, library.lastSyncedAt, countPending(library));
      const outcome = await engine.sync(library);
      if (outcome.ok) setLibrary(outcome.library);
    },
    signOut: async () => {
      tokenRef.current = null;
      engine.cancelRetry();
      engine.setRemoteConnected(false);
      setGoogleEmail(null);
      await SecureStore.deleteItemAsync(TOKEN_KEY).catch(() => undefined);
      await SecureStore.deleteItemAsync(EMAIL_KEY).catch(() => undefined);
      // Local data is preserved; only the remote link is dropped.
      setLibrary(x => markClean(x));
    },
  }), [library, loading, onboardingDone, syncState, googleEmail, mutate, engine]);

  return <Context.Provider value={value}>{children}</Context.Provider>;
}

export function useApp() {
  const v = useContext(Context);
  if (!v) throw new Error('useApp must be inside AppProvider');
  return v;
}
