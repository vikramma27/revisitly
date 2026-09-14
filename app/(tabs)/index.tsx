import React, { useState } from 'react';
import { Pressable, ScrollView, Text, TextInput, View } from 'react-native';
import { Link } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { useApp } from '@/lib/provider';

export default function LibraryScreen() {
  const { library, addTopic } = useApp();
  const [newTopic, setNewTopic] = useState('');
  const total = library.topics.reduce((n, t) => n + t.resources.length, 0);
  const filtered = library.topics;
  return <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 18, maxWidth: 900, width: '100%', alignSelf: 'center' }}>
    <View style={{ paddingTop: 12, gap: 7 }}><Text style={{ letterSpacing: 2.2, fontWeight: '900', color: colors.muted, fontSize: 12 }}>REVISITLY</Text><Text selectable style={{ fontSize: 36, fontWeight: '900', letterSpacing: -1.2, color: colors.ink }}>Your learning, in order.</Text><Text selectable style={{ color: colors.muted, fontSize: 15, lineHeight: 22 }}>Save what matters. Find it again when it matters.</Text></View>
    <View style={{ flexDirection: 'row', gap: 10 }}><Surface style={{ flex: 1 }}><Text style={{ color: colors.muted, fontSize: 11, fontWeight: '800' }}>TOPICS</Text><Text style={{ fontSize: 28, fontWeight: '900', marginTop: 4 }}>{library.topics.length}</Text></Surface><Surface style={{ flex: 1 }}><Text style={{ color: colors.muted, fontSize: 11, fontWeight: '800' }}>RESOURCES</Text><Text style={{ fontSize: 28, fontWeight: '900', marginTop: 4 }}>{total}</Text></Surface></View>
    <Link href="/search" asChild><Pressable accessibilityRole="button" accessibilityLabel="Search your library" style={{ backgroundColor: colors.paper, borderWidth: 1, borderColor: colors.line, borderRadius: 15, padding: 15 }}><Text style={{ color: '#99958C', fontSize: 15 }}>Search your library</Text></Pressable></Link>
    <Surface><Text style={{ fontWeight: '900', fontSize: 18 }}>New topic</Text><View style={{ flexDirection: 'row', gap: 8, marginTop: 12 }}><TextInput value={newTopic} onChangeText={setNewTopic} placeholder="e.g. Piping Stress" placeholderTextColor="#99958C" style={{ flex: 1, backgroundColor: colors.canvas, borderRadius: 13, paddingHorizontal: 14 }} /><Pressable onPress={() => { if (newTopic.trim()) { addTopic(newTopic.trim()); setNewTopic(''); } }} style={{ paddingHorizontal: 17, borderRadius: 13, backgroundColor: colors.accent, justifyContent: 'center' }}><Text style={{ color: '#fff', fontWeight: '800' }}>Create</Text></Pressable></View></Surface>
    <View style={{ gap: 10 }}>{filtered.map(t => <Link key={t.id} href={`/topic/${t.id}`} asChild><Pressable><Surface style={{ flexDirection: 'row', alignItems: 'center', gap: 14 }}><View style={{ width: 12, height: 52, borderRadius: 7, backgroundColor: t.color }} /><View style={{ flex: 1, gap: 4 }}><Text selectable style={{ fontWeight: '900', fontSize: 18 }}>{t.title}</Text><Text style={{ color: colors.muted }}>{t.resources.length} saved item{t.resources.length === 1 ? '' : 's'}</Text></View><Text style={{ fontSize: 22, color: colors.muted }}>›</Text></Surface></Pressable></Link>)}</View>
  </ScrollView>;
}
