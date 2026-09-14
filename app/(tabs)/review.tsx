import React from 'react';
import { ScrollView, Text, View } from 'react-native';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { ResourceCard } from '@/components/ResourceCard';
import { useApp } from '@/lib/provider';
export default function ReviewScreen() {
  const { library, updateResourceStatus } = useApp();
  const items = library.topics.flatMap(t => t.resources.filter(r => r.status !== 'done').map(r => ({ t, r })));
  return <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 18, maxWidth: 900, width: '100%', alignSelf: 'center' }}><View style={{ paddingTop: 12, gap: 7 }}><Text style={{ letterSpacing: 2.2, fontWeight: '900', color: colors.muted, fontSize: 12 }}>REVISIT</Text><Text style={{ fontSize: 34, fontWeight: '900', color: colors.ink }}>Come back to it.</Text><Text style={{ color: colors.muted, lineHeight: 21 }}>A quiet queue of things you deliberately chose not to lose.</Text></View><Surface><Text style={{ fontSize: 17, fontWeight: '900' }}>{items.length} item{items.length === 1 ? '' : 's'} waiting</Text>{items.length === 0 ? <Text style={{ color: colors.muted, marginTop: 8 }}>Nothing waiting. Your library is caught up.</Text> : items.map(({ t, r }) => <ResourceCard key={r.id} resource={r} onStatus={s => updateResourceStatus(t.id, r.id, s)} />)}</Surface></ScrollView>;
}
