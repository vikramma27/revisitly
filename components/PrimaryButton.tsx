import React from 'react';
import { Pressable, Text, type PressableProps, type StyleProp, type ViewStyle } from 'react-native';
import { colors, radii } from '@/constants/theme';

type Variant = 'ink' | 'accent' | 'ghost';

export function PrimaryButton({ children, style, variant = 'ink', ...props }: PressableProps & { children: React.ReactNode; style?: StyleProp<ViewStyle>; variant?: Variant }) {
  const fills: Record<Variant, { bg: string; fg: string }> = {
    ink: { bg: colors.ink, fg: colors.paper },
    accent: { bg: colors.accent, fg: '#fff' },
    ghost: { bg: 'transparent', fg: colors.accent },
  };
  const v = fills[variant];
  return (
    <Pressable
      {...props}
      style={({ pressed }) => [
        {
          minHeight: 50,
          paddingHorizontal: 20,
          borderRadius: radii.md,
          backgroundColor: pressed && variant !== 'ghost' ? (variant === 'ink' ? '#000' : colors.accentInk) : v.bg,
          borderWidth: variant === 'ghost' ? 1 : 0,
          borderColor: colors.line,
          alignItems: 'center',
          justifyContent: 'center',
          transform: [{ translateY: pressed ? 1 : 0 }],
          opacity: props.disabled ? 0.45 : 1,
        },
        typeof style === 'function' ? undefined : style,
      ]}
    >
      <Text style={{ color: v.fg, fontWeight: '700', fontSize: 15 }}>{children}</Text>
    </Pressable>
  );
}


