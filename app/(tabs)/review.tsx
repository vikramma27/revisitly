import React from 'react';
import { ScrollView, Text, View } from 'react-native';
import { Link } from 'expo-router';
import { colors, type } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { ScreenHeader } from '@/components/ScreenHeader';
import { EmptyState } from '@/components/EmptyState';
import { ResourceCard } from '@/components/ResourceCard';
import { useApp } from '@/lib/provider';

export default function ReviewScreen() {
  const { library, updateResourceStatus } = useApp();
  const items = library.topics.flatMap(t => t.resources.filter(r => r.status !== 'done').map(r => ({ t, r })));
  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 16, maxWidth: 880, width: '100%', alignSelf: 'center' }}>
      <ScreenHeader eyebrow="Revisit" title="Come back to it." caption="A quiet queue of things you deliberately chose not to lose." />
      {items.length === 0 ? (
        <Surface>
          <EmptyState
            title="Nothing waiting"
            detail="Your library is caught up. New resources land here until you mark them done."
            action={<Link href="/(tabs)" asChild><Text style={{ color: colors.accent, fontWeight: '700', fontSize: 15, marginTop: 6 }}>Browse your library</Text></Link>}
          />
        </Surface>
      ) : (
        <Surface style={{ paddingVertical: 2, paddingHorizontal: 16, gap: 2 }}>
          <View style={{ paddingVertical: 14, borderBottomWidth: 1, borderBottomColor: colors.line }}>
            <Text style={{ ...type.heading, fontSize: 15 }}>{items.length} item{items.length === 1 ? '' : 's'} waiting</Text>
          </View>
          {items.map(({ t, r }) => (
            <ResourceCard key={r.id} resource={r} onStatus={s => updateResourceStatus(t.id, r.id, s)} />
          ))}
        </Surface>
      )}
    </ScrollView>
  );
}


