import React from 'react';
import { Pressable, ScrollView, Text, View } from 'react-native';
import { Stack } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { PrimaryButton } from '@/components/PrimaryButton';
import { useApp } from '@/lib/provider';
import { useGoogleAuth } from '@/lib/google-auth';

export default function SignInScreen() {
  const { googleEmail, signInWithGoogle, signOut, syncState } = useApp();
  const { request, promptAsync, redirectUri } = useGoogleAuth();

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 16, maxWidth: 640, width: '100%', alignSelf: 'center' }}>
      <Stack.Screen options={{ headerShown: true, title: 'Google', headerBackTitle: 'Back', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} />
      <Text style={{ fontSize: 30, fontWeight: '900', color: colors.ink }}>Connect Google Drive</Text>

      {googleEmail ? (
        <Surface style={{ gap: 10 }}>
          <Text style={{ fontWeight: '800', fontSize: 16 }}>Connected</Text>
          <Text style={{ color: colors.muted }}>{googleEmail}</Text>
          <Text style={{ color: colors.muted, fontSize: 13, lineHeight: 19 }}>Sync status: {syncState.status}{syncState.lastSyncedAt ? ` · last synced ${new Date(syncState.lastSyncedAt).toLocaleString()}` : ''}</Text>
          <Pressable onPress={() => void signOut()} accessibilityRole="button" style={{ minHeight: 44, alignItems: 'center', justifyContent: 'center' }}>
            <Text style={{ color: colors.danger, fontWeight: '800' }}>Sign out</Text>
          </Pressable>
          <Text style={{ color: colors.muted, fontSize: 12, lineHeight: 18 }}>Signing out keeps your library on this device. Only the Drive connection is removed.</Text>
        </Surface>
      ) : (
        <Surface style={{ gap: 12 }}>
          <Text style={{ color: colors.muted, lineHeight: 22 }}>
            Revisitly stores your library in the Drive application-data folder of your own Google account — a private space no other app or person can read. Without it, everything still works on this device.
          </Text>
          <PrimaryButton
            disabled={!request}
            onPress={() => {
              void promptAsync().then(async res => {
                const token = (res as unknown as { type?: string; access_token?: string });
                if (token?.type?.startsWith('success') && typeof token.access_token === 'string') {
                  await signInWithGoogle(token.access_token);
                }
              });
            }}
          >
            {request ? 'Connect Google account' : 'Add a Google client ID first'}
          </PrimaryButton>
          <Text selectable style={{ color: colors.muted, fontSize: 12 }}>Redirect URI: {redirectUri}</Text>
        </Surface>
      )}

      <View style={{ gap: 8 }}>
        <Text style={{ fontWeight: '900', fontSize: 16 }}>Setup required</Text>
        <Text style={{ color: colors.muted, lineHeight: 21 }}>
          To enable this, create an OAuth client ID in Google Cloud Console with the Drive.appdata scope, and set EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID in your .env file. See docs/GOOGLE_SETUP.md.
        </Text>
      </View>
    </ScrollView>
  );
}


