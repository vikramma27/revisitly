import React from 'react';
import { Text, View } from 'react-native';
import { type } from '@/constants/theme';

/** Screen header pattern: eyebrow → display title → one-line caption. */
export function ScreenHeader({ eyebrow, title, caption, right }: { eyebrow: string; title: string; caption?: string; right?: React.ReactNode }) {
  return (
    <View style={{ paddingTop: 16, gap: 6, flexDirection: 'row', alignItems: 'flex-start' }}>
      <View style={{ flex: 1, gap: 6 }}>
        <Text style={type.eyebrow}>{eyebrow.toUpperCase()}</Text>
        <Text selectable style={type.display}>{title}</Text>
        {caption ? <Text style={type.caption}>{caption}</Text> : null}
      </View>
      {right}
    </View>
  );
}

/** A quiet status dot: idle/pending/error/syncing/offline states. */
export function StatusDot({ color }: { color: string }) {
  return <View style={{ width: 8, height: 8, borderRadius: 4, backgroundColor: color }} />;
}

