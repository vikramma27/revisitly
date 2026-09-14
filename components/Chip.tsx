import React from 'react';
import { Pressable, Text } from 'react-native';
import { colors, radii } from '@/constants/theme';

export function Chip({ label, selected, onPress, accessibilityLabel }: { label: string; selected?: boolean; onPress?: () => void; accessibilityLabel?: string }) {
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel ?? label}
      accessibilityState={selected !== undefined ? { selected } : undefined}
      style={({ pressed }) => ({
        paddingVertical: 9,
        paddingHorizontal: 14,
        borderRadius: radii.pill,
        backgroundColor: selected ? colors.accentSoft : colors.soft,
        opacity: pressed ? 0.8 : 1,
      })}
    >
      <Text style={{ fontSize: 13, fontWeight: selected ? '700' : '500', color: selected ? colors.accent : colors.muted }}>{label}</Text>
    </Pressable>
  );
}

