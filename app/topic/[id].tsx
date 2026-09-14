import React from 'react';
import { ScrollView, Text, View } from 'react-native';
import { Stack, useLocalSearchParams } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { ResourceCard } from '@/components/ResourceCard';
import { useApp } from '@/lib/provider';
export default function TopicScreen() {
 const { id } = useLocalSearchParams<{ id: string }>(); const { library, updateResourceStatus } = useApp(); const topic = library.topics.find(t => t.id === id);
 if (!topic) return <View style={{ flex: 1, backgroundColor: colors.canvas, padding: 24 }}><Text>Topic not found.</Text></View>;
 return <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 18, maxWidth: 900, width: '100%', alignSelf: 'center' }}><Stack.Screen options={{ headerShown: true, title: topic.title, headerBackTitle: 'Library', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} /><View style={{ paddingTop: 12, gap: 8 }}><View style={{ width: 14, height: 54, borderRadius: 8, backgroundColor: topic.color }} /><Text selectable style={{ fontSize: 34, fontWeight: '900', color: colors.ink }}>{topic.title}</Text><Text style={{ color: colors.muted }}>{topic.resources.length} saved resource{topic.resources.length === 1 ? '' : 's'}</Text></View><Surface>{topic.resources.length === 0 ? <Text style={{ color: colors.muted }}>Nothing here yet. Use Add to save your first resource.</Text> : topic.resources.map(r => <ResourceCard key={r.id} resource={r} onStatus={s => updateResourceStatus(topic.id, r.id, s)} />)}</Surface></ScrollView>;
}
