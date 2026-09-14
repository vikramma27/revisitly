import React from 'react';
import { Text, View } from 'react-native';
import { colors, type } from '@/constants/theme';

/** A composed empty state: states what lives here and teaches the next action. */
export function EmptyState({ title, detail, action }: { title: string; detail: string; action?: React.ReactNode }) {
  return (
    <View style={{ alignItems: 'center', paddingVertical: 28, paddingHorizontal: 12, gap: 8 }}>
      <View style={{ width: 34, height: 3, borderRadius: 2, backgroundColor: colors.line }} />
      <Text style={{ ...type.heading, textAlign: 'center' }}>{title}</Text>
      <Text style={{ ...type.caption, textAlign: 'center', maxWidth: 340 }}>{detail}</Text>
      {action}
    </View>
  );
}

