import React from 'react';
import { Linking, Pressable, Text, View } from 'react-native';
import { useRouter } from 'expo-router';
import type { Resource } from '@/types/models';
import { colors } from '@/constants/theme';

export function ResourceCard({ resource, onStatus }: { resource: Resource; onStatus: (s: Resource['status']) => void }) {
  const router = useRouter();
  const open = () => {
    if (resource.url) Linking.openURL(resource.url);
    else router.push(`/resource/${resource.id}`);
  };
  return (
    <View style={{ gap: 10, paddingVertical: 15, borderBottomWidth: 1, borderBottomColor: colors.line }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Pressable onPress={() => router.push(`/resource/${resource.id}`)} accessibilityRole="button" accessibilityLabel={`Open details for ${resource.title}`} hitSlop={8}>
          <View style={{ width: 34, height: 34, borderRadius: 10, backgroundColor: colors.soft, alignItems: 'center', justifyContent: 'center' }}>
            <Text style={{ fontWeight: '900', color: colors.ink, fontSize: 11 }}>{resource.kind === 'link' ? '↗' : resource.kind === 'pdf' ? 'PDF' : 'FILE'}</Text>
          </View>
        </Pressable>
        <View style={{ flex: 1, gap: 3 }}>
          <Pressable onPress={open} accessibilityRole="button" accessibilityLabel={resource.url ? `Open ${resource.title}` : undefined}>
            <Text selectable style={{ fontWeight: '800', fontSize: 15 }}>{resource.title}</Text>
          </Pressable>
          <Text style={{ color: colors.muted, fontSize: 12 }}>
            {resource.status === 'done' ? 'Reviewed' : resource.status === 'reading' ? 'In progress' : 'To revisit'}
            {resource.dirty ? ' · unsynced change' : ''}
          </Text>
        </View>
      </View>
      <View style={{ flexDirection: 'row', gap: 7 }}>
        {(['unread', 'reading', 'done'] as const).map(s => (
          <Pressable
            key={s}
            onPress={() => onStatus(s)}
            accessibilityRole="button"
            accessibilityLabel={`Mark ${resource.title} as ${s === 'unread' ? 'later' : s === 'reading' ? 'reading' : 'done'}`}
            style={{ minHeight: 36, paddingVertical: 6, paddingHorizontal: 10, borderRadius: 9, backgroundColor: resource.status === s ? colors.accentSoft : colors.canvas }}
          >
            <Text style={{ fontSize: 11, fontWeight: '700', color: resource.status === s ? colors.accent : colors.muted }}>{s === 'unread' ? 'Later' : s === 'reading' ? 'Reading' : 'Done'}</Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

