import React from 'react';
import { Pressable, ScrollView, Text, View } from 'react-native';
import { Link, Stack } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { PrimaryButton } from '@/components/PrimaryButton';
import { useApp } from '@/lib/provider';

const STATUS_COPY: Record<string, { label: string; detail: string; color: string }> = {
  offline: { label: 'Local only', detail: 'No Google account connected. Everything works offline and is stored on this device.', color: colors.muted },
  idle: { label: 'Up to date', detail: 'Your library matches the remote copy.', color: colors.accent },
  pending: { label: 'Changes waiting', detail: 'Local edits will be pushed on the next sync.', color: colors.amber },
  syncing: { label: 'Syncing…', detail: 'Talking to Google Drive.', color: colors.accent },
  error: { label: 'Sync problem', detail: 'The last attempt failed. It will retry automatically with backoff.', color: colors.danger },
};

export default function SyncScreen() {
  const { syncState, sync, googleEmail } = useApp();
  const s = syncState;
  const copy = STATUS_COPY[s.status] ?? STATUS_COPY.offline;

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 16, maxWidth: 700, width: '100%', alignSelf: 'center' }}>
      <Stack.Screen options={{ headerShown: true, title: 'Sync', headerBackTitle: 'Back', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} />
      <Text style={{ fontSize: 30, fontWeight: '900', color: colors.ink }}>Sync state</Text>

      <Surface style={{ gap: 8 }}>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
          <View style={{ width: 10, height: 10, borderRadius: 5, backgroundColor: copy.color }} />
          <Text style={{ fontSize: 18, fontWeight: '900' }}>{copy.label}</Text>
        </View>
        <Text style={{ color: colors.muted, lineHeight: 21 }}>{copy.detail}</Text>
        {s.lastError ? <Text style={{ color: colors.danger, fontSize: 13 }}>{s.lastError}</Text> : null}
        {s.nextRetryAt ? <Text style={{ color: colors.muted, fontSize: 13 }}>Next retry at {new Date(s.nextRetryAt).toLocaleTimeString()} (attempt {s.attempts})</Text> : null}
        {s.lastSyncedAt ? <Text style={{ color: colors.muted, fontSize: 13 }}>Last synced {new Date(s.lastSyncedAt).toLocaleString()}</Text> : null}
        <Text style={{ color: colors.muted, fontSize: 13 }}>Pending local changes: {s.pendingCount}</Text>
        {googleEmail ? <Text style={{ color: colors.muted, fontSize: 13 }}>Account: {googleEmail}</Text> : null}
        <PrimaryButton onPress={() => void sync()} disabled={s.status === 'syncing' || s.status === 'offline'}>
          {s.status === 'syncing' ? 'Syncing…' : s.status === 'offline' ? 'Connect Google first' : 'Sync now'}
        </PrimaryButton>
      </Surface>

      {s.conflicts.length > 0 ? (
        <Surface style={{ gap: 10, borderColor: colors.amber }}>
          <Text style={{ fontSize: 17, fontWeight: '900' }}>{s.conflicts.length} conflic{s.conflicts.length === 1 ? 't' : 'ts'}</Text>
          <Text style={{ color: colors.muted, lineHeight: 21 }}>Both copies changed. Nothing was overwritten — review and keep what you want.</Text>
          {s.conflicts.map((c, i) => (
            <View key={`${c.id}-${i}`} style={{ borderTopWidth: 1, borderTopColor: colors.line, paddingTop: 10, gap: 3 }}>
              <Text style={{ fontWeight: '800' }}>{c.kind} · {c.field}</Text>
              <Text style={{ color: colors.muted, fontSize: 13 }}>Local: {c.local}</Text>
              <Text style={{ color: colors.muted, fontSize: 13 }}>Remote: {c.remote}</Text>
            </View>
          ))}
          <Text style={{ color: colors.muted, fontSize: 12, lineHeight: 18 }}>Default strategy: your local edit is kept and will be pushed. To take the remote version instead, edit the item after the next pull.</Text>
        </Surface>
      ) : null}

      <Surface style={{ gap: 8 }}>
        <Text style={{ fontSize: 17, fontWeight: '900' }}>How sync works</Text>
        <Text style={{ color: colors.muted, lineHeight: 22 }}>
          Data lives in your Google Drive application-data folder — a private space only this app can read. Every change is tracked locally and pushed as a single revision-checked write, so syncs are idempotent and safe to retry. Your library still works fully offline.
        </Text>
      </Surface>

      <Link href="/sign-in" asChild>
        <Pressable style={{ minHeight: 44, alignItems: 'center', justifyContent: 'center' }}>
          <Text style={{ color: colors.accent, fontWeight: '800' }}>Manage Google connection</Text>
        </Pressable>
      </Link>
    </ScrollView>
  );
}

