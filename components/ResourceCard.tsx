import React from 'react';
import { Linking, Pressable, Text, View } from 'react-native';
import { useRouter } from 'expo-router';
import type { Resource } from '@/types/models';
import { colors, radii, type } from '@/constants/theme';

const STATUS_LABEL = { unread: 'To revisit', reading: 'In progress', done: 'Reviewed' } as const;

export function ResourceCard({ resource, onStatus }: { resource: Resource; onStatus: (s: Resource['status']) => void }) {
  const router = useRouter();
  const open = () => {
    if (resource.url) Linking.openURL(resource.url);
    else router.push(`/resource/${resource.id}`);
  };
  return (
    <View style={{ paddingVertical: 14, borderBottomWidth: 1, borderBottomColor: colors.line, gap: 10 }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 12 }}>
        <Pressable
          onPress={() => router.push(`/resource/${resource.id}`)}
          accessibilityRole="button"
          accessibilityLabel={`Open details for ${resource.title}`}
          hitSlop={8}
          style={({ pressed }) => ({ opacity: pressed ? 0.7 : 1 })}
        >
          <View style={{ width: 36, height: 36, borderRadius: radii.sm, backgroundColor: colors.soft, alignItems: 'center', justifyContent: 'center' }}>
            <Text style={{ ...type.mono, color: colors.muted }}>{resource.kind === 'link' ? '↗' : resource.kind === 'pdf' ? 'PDF' : 'FILE'}</Text>
          </View>
        </Pressable>
        <View style={{ flex: 1, gap: 2 }}>
          <Pressable onPress={open} accessibilityRole="button" accessibilityLabel={resource.url ? `Open ${resource.title}` : `Open details for ${resource.title}`}>
            <Text selectable style={{ ...type.heading, fontSize: 15.5 }}>{resource.title}</Text>
          </Pressable>
          <Text style={type.caption}>
            {STATUS_LABEL[resource.status]}
            {resource.dirty ? ' · unsynced change' : ''}
          </Text>
        </View>
      </View>
      <View style={{ flexDirection: 'row', gap: 6 }}>
        {(['unread', 'reading', 'done'] as const).map(s => (
          <Pressable
            key={s}
            onPress={() => onStatus(s)}
            accessibilityRole="button"
            accessibilityLabel={`Mark ${resource.title} as ${s === 'unread' ? 'later' : s === 'reading' ? 'reading' : 'done'}`}
            accessibilityState={{ selected: resource.status === s }}
            style={({ pressed }) => ({
              minHeight: 36,
              paddingVertical: 7,
              paddingHorizontal: 11,
              borderRadius: radii.pill,
              backgroundColor: resource.status === s ? colors.accentSoft : colors.soft,
              opacity: pressed ? 0.8 : 1,
            })}
          >
            <Text style={{ fontSize: 11.5, fontWeight: resource.status === s ? '700' : '500', color: resource.status === s ? colors.accent : colors.muted }}>
              {s === 'unread' ? 'Later' : s === 'reading' ? 'Reading' : 'Done'}
            </Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}



