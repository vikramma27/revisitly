import React from 'react';
import { Pressable, Text, type PressableProps, type StyleProp, type ViewStyle } from 'react-native';
import { colors, radii } from '@/constants/theme';
export function PrimaryButton({ children, style, ...props }: PressableProps & { children: React.ReactNode; style?: StyleProp<ViewStyle> }) {
  return <Pressable {...props} style={({ pressed }) => [{ minHeight: 50, paddingHorizontal: 18, borderRadius: radii.md, backgroundColor: pressed ? '#000' : colors.ink, alignItems: 'center', justifyContent: 'center', opacity: props.disabled ? 0.45 : 1 }, typeof style === 'function' ? undefined : style]}><Text style={{ color: '#fff', fontWeight: '800', fontSize: 15 }}>{children}</Text></Pressable>;
}
