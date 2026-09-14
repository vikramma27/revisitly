import React, { useMemo, useState } from 'react';
import { ScrollView, Text, TextInput, View } from 'react-native';
import { Link, Stack } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { useApp } from '@/lib/provider';
import type { Resource, Topic } from '@/types/models';

export default function SearchScreen() {
  const { library } = useApp();
  const [query, setQuery] = useState('');

  const results = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return [];
    const hits: { topic: Topic; resource: Resource; reason: string }[] = [];
    for (const t of library.topics) {
      for (const r of t.resources) {
        if (r.title.toLowerCase().includes(q)) hits.push({ topic: t, resource: r, reason: 'title' });
        else if (r.tags.some(tag => tag.toLowerCase().includes(q))) hits.push({ topic: t, resource: r, reason: 'tag' });
        else if (r.note?.toLowerCase().includes(q)) hits.push({ topic: t, resource: r, reason: 'note' });
        else if (t.title.toLowerCase().includes(q)) hits.push({ topic: t, resource: r, reason: 'topic' });
      }
    }
    return hits;
  }, [library, query]);

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 14, maxWidth: 900, width: '100%', alignSelf: 'center' }} keyboardShouldPersistTaps="handled">
      <Stack.Screen options={{ headerShown: true, title: 'Search', headerBackTitle: 'Back', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} />
      <TextInput
        value={query}
        onChangeText={setQuery}
        placeholder="Titles, notes, tags, topics…"
        placeholderTextColor="#98948A"
        autoFocus
        accessibilityLabel="Search your library"
        style={{ backgroundColor: colors.paper, borderWidth: 1, borderColor: colors.line, borderRadius: 15, padding: 15, fontSize: 15 }}
      />
      {query.trim() === '' ? (
        <Text style={{ color: colors.muted, lineHeight: 22, paddingTop: 8 }}>Search is global and forgiving — partial words are enough.</Text>
      ) : results.length === 0 ? (
        <Surface><Text style={{ fontWeight: '800' }}>No matches for “{query.trim()}”</Text><Text style={{ color: colors.muted, marginTop: 6 }}>Try a shorter fragment, or add the resource first.</Text></Surface>
      ) : (
        <View style={{ gap: 10 }}>
          {results.map(({ topic, resource, reason }) => (
            <Link key={resource.id} href={`/resource/${resource.id}`} asChild>
              <Surface style={{ flexDirection: 'row', alignItems: 'center', gap: 12 }}>
                <View style={{ flex: 1, gap: 3 }}>
                  <Text selectable style={{ fontWeight: '800', fontSize: 15 }}>{resource.title}</Text>
                  <Text style={{ color: colors.muted, fontSize: 12 }}>in {topic.title} · matched by {reason}</Text>
                </View>
                <Text style={{ fontSize: 20, color: colors.muted }}>›</Text>
              </Surface>
            </Link>
          ))}
        </View>
      )}
    </ScrollView>
  );
}

