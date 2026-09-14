import React from 'react';
import { Redirect } from 'expo-router';
import { useApp } from '@/lib/provider';

export default function Index() {
  const { onboardingDone, loading } = useApp();
  if (loading || onboardingDone === null) return null;
  if (!onboardingDone) return <Redirect href="/onboarding" />;
  return <Redirect href="/(tabs)" />;
}

