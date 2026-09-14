import React from 'react';
import { View, type ViewProps } from 'react-native';
import { colors, radii } from '@/constants/theme';
export function Surface({ children, style, ...props }: ViewProps) {
  return <View {...props} style={[{ backgroundColor: colors.paper, borderWidth: 1, borderColor: colors.line, borderRadius: radii.lg, padding: 18 }, style]}>{children}</View>;
}

