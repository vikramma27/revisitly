import React from 'react';
import { Linking, Pressable, ScrollView, Text, View } from 'react-native';
import { Link } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { PrimaryButton } from '@/components/PrimaryButton';
import { useApp } from '@/lib/provider';

export default function SettingsScreen() {
  const { library, syncState, googleEmail, sync } = useApp();
  const resourceCount = library.topics.reduce((n, t) => n + t.resources.length, 0);

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 14, maxWidth: 700, width: '100%', alignSelf: 'center' }}>
      <View style={{ paddingTop: 12, gap: 7 }}>
        <Text style={{ letterSpacing: 2.2, fontWeight: '900', color: colors.muted, fontSize: 12 }}>SETTINGS</Text>
        <Text style={{ fontSize: 34, fontWeight: '900', color: colors.ink }}>Your Revisitly.</Text>
      </View>

      <Surface style={{ gap: 10 }}>
        <Text style={{ fontSize: 18, fontWeight: '900' }}>Sync</Text>
        <Text style={{ color: colors.muted, lineHeight: 21 }}>
          {syncState.status === 'offline' && 'Local only. Connect Google Drive to keep your library across devices.'}
          {syncState.status === 'idle' && 'Up to date.'}
          {syncState.status === 'pending' && `${syncState.pendingCount} local change${syncState.pendingCount === 1 ? '' : 's'} waiting to sync.`}
          {syncState.status === 'syncing' && 'Syncing…'}
          {syncState.status === 'error' && syncState.lastError}
        </Text>
        {syncState.lastSyncedAt ? <Text style={{ color: colors.muted, fontSize: 13 }}>Last synced {new Date(syncState.lastSyncedAt).toLocaleString()}</Text> : null}
        {syncState.conflicts.length > 0 ? <Text style={{ color: colors.amber, fontWeight: '700', fontSize: 13 }}>{syncState.conflicts.length} conflict{syncState.conflicts.length === 1 ? '' : 's'} to review</Text> : null}
        <View style={{ flexDirection: 'row', gap: 10 }}>
          <PrimaryButton onPress={() => void sync()} disabled={syncState.status === 'syncing'} style={{ flex: 1 }}>
            {syncState.status === 'syncing' ? 'Syncing…' : 'Sync now'}
          </PrimaryButton>
        </View>
        <Link href="/sync" asChild>
          <Pressable accessibilityRole="button" style={{ minHeight: 44, alignItems: 'center', justifyContent: 'center' }}>
            <Text style={{ color: colors.accent, fontWeight: '800' }}>Sync details & conflicts</Text>
          </Pressable>
        </Link>
      </Surface>

      <Surface style={{ gap: 10 }}>
        <Text style={{ fontSize: 18, fontWeight: '900' }}>Google & Drive</Text>
        <Text selectable style={{ color: colors.muted, lineHeight: 21 }}>
          {googleEmail
            ? `Connected as ${googleEmail}. Your library lives in this account's Drive application-data folder.`
            : 'Connect the Google account that should own your Revisitly data. Optional — the app works fully offline.'}
        </Text>
        <Link href="/sign-in" asChild>
          <PrimaryButton>{googleEmail ? 'Manage connection' : 'Connect Google'}</PrimaryButton>
        </Link>
      </Surface>

      <Surface style={{ gap: 8 }}>
        <Text style={{ fontSize: 18, fontWeight: '900' }}>Library</Text>
        <Text style={{ color: colors.muted }}>{library.topics.length} topic{library.topics.length === 1 ? '' : 's'} · {resourceCount} resource{resourceCount === 1 ? '' : 's'}</Text>
        <Text style={{ color: colors.muted, fontSize: 13, lineHeight: 19 }}>Everything is stored locally in SQLite and survives restarts. Data belongs to you.</Text>
      </Surface>

      <Pressable onPress={() => Linking.openURL('https://github.com/')} accessibilityRole="link" style={{ minHeight: 44, alignItems: 'center', justifyContent: 'center' }}>
        <Text style={{ color: colors.muted, fontSize: 13 }}>Revisitly 1.0</Text>
      </Pressable>
    </ScrollView>
  );
}


