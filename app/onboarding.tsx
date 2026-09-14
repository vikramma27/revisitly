import React from 'react';
import { ScrollView, Text, View } from 'react-native';
import { Stack } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { PrimaryButton } from '@/components/PrimaryButton';
import { useApp } from '@/lib/provider';

export default function OnboardingScreen() {
  const { completeOnboarding } = useApp();
  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 24, gap: 18, maxWidth: 640, width: '100%', alignSelf: 'center', justifyContent: 'center', flexGrow: 1 }}>
      <Stack.Screen options={{ headerShown: false }} />
      <View style={{ gap: 8 }}>
        <Text style={{ letterSpacing: 2.2, fontWeight: '900', color: colors.muted, fontSize: 12 }}>WELCOME TO REVISITLY</Text>
        <Text style={{ fontSize: 34, fontWeight: '900', color: colors.ink }}>A quiet place for what you&apos;re learning.</Text>
      </View>
      <View style={{ gap: 12 }}>
        {[
          ['1', 'Create topics that match how you think', 'Not folders. Not notebooks. Just the categories you actually return to.'],
          ['2', 'Save resources in seconds', 'A title and a link is enough. Notes and tags are optional.'],
          ['3', 'Come back deliberately', 'The Revisit queue keeps unfinished reading in front of you — without guilt or gamification.'],
        ].map(([n, t, d]) => (
          <Surface key={n} style={{ flexDirection: 'row', gap: 14 }}>
            <Text style={{ fontSize: 20, fontWeight: '900', color: colors.accent }}>{n}</Text>
            <View style={{ flex: 1, gap: 3 }}>
              <Text style={{ fontWeight: '800', fontSize: 16 }}>{t}</Text>
              <Text style={{ color: colors.muted, lineHeight: 20 }}>{d}</Text>
            </View>
          </Surface>
        ))}
      </View>
      <PrimaryButton onPress={completeOnboarding}>Start your library</PrimaryButton>
      <Text style={{ color: colors.muted, fontSize: 13, textAlign: 'center', lineHeight: 19 }}>
        Revisitly works fully offline. You can connect Google Drive later, only if you want your library on more than one device.
      </Text>
    </ScrollView>
  );
}

