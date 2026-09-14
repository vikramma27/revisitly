import React, { useState } from 'react';
import { Pressable, ScrollView, Text, TextInput, View } from 'react-native';
import { Link } from 'expo-router';
import { colors, radii, type } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { ScreenHeader } from '@/components/ScreenHeader';
import { EmptyState } from '@/components/EmptyState';
import { useApp } from '@/lib/provider';

const inputStyle = { backgroundColor: colors.soft, borderRadius: radii.sm, paddingVertical: 13, paddingHorizontal: 14, fontSize: 15, color: colors.ink } as const;

export default function LibraryScreen() {
  const { library, addTopic } = useApp();
  const [newTopic, setNewTopic] = useState('');
  const total = library.topics.reduce((n, t) => n + t.resources.length, 0);

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 18, maxWidth: 880, width: '100%', alignSelf: 'center' }}>
      <ScreenHeader eyebrow="Revisitly" title="Your learning, in order." caption="Save what matters. Find it again when it matters." />

      <Link href="/search" asChild>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Search your library"
          style={({ pressed }) => ({ backgroundColor: colors.paper, borderWidth: 1, borderColor: colors.line, borderRadius: radii.sm, padding: 14, opacity: pressed ? 0.85 : 1 })}
        >
          <Text style={{ color: colors.faint, fontSize: 15 }}>Search your library</Text>
        </Pressable>
      </Link>

      <Surface style={{ gap: 10 }}>
        <Text style={type.heading}>New topic</Text>
        <View style={{ flexDirection: 'row', gap: 8 }}>
          <TextInput
            value={newTopic}
            onChangeText={setNewTopic}
            placeholder="e.g. Piping Stress"
            placeholderTextColor={colors.faint}
            style={[inputStyle, { flex: 1 }]}
            onSubmitEditing={() => { if (newTopic.trim()) { addTopic(newTopic.trim()); setNewTopic(''); } }}
          />
          <Pressable
            onPress={() => { if (newTopic.trim()) { addTopic(newTopic.trim()); setNewTopic(''); } }}
            accessibilityRole="button"
            accessibilityLabel="Create topic"
            style={({ pressed }) => ({ paddingHorizontal: 18, borderRadius: radii.sm, backgroundColor: pressed ? colors.accentInk : colors.accent, justifyContent: 'center' })}
          >
            <Text style={{ color: '#fff', fontWeight: '700' }}>Create</Text>
          </Pressable>
        </View>
      </Surface>

      {library.topics.length === 0 ? (
        <Surface><EmptyState title="Your library starts with a topic" detail="Name the subjects you actually return to. One is enough to begin." /></Surface>
      ) : (
        <View>
          {library.topics.map(t => (
            <Link key={t.id} href={`/topic/${t.id}`} asChild>
              <Pressable
                accessibilityRole="button"
                accessibilityLabel={`Open topic ${t.title}`}
                style={({ pressed }) => ({
                  flexDirection: 'row', alignItems: 'center', gap: 14, paddingVertical: 15,
                  borderBottomWidth: 1, borderBottomColor: colors.line, opacity: pressed ? 0.75 : 1,
                })}
              >
                <View style={{ width: 4, height: 40, borderRadius: 2, backgroundColor: t.color }} />
                <View style={{ flex: 1, gap: 2 }}>
                  <Text selectable style={{ ...type.heading, fontSize: 16.5 }}>{t.title}</Text>
                  <Text style={type.caption}>{t.resources.length === 0 ? 'Empty — add the first resource' : `${t.resources.length} resource${t.resources.length === 1 ? '' : 's'} · ${t.resources.filter(r => r.status !== 'done').length} to revisit`}</Text>
                </View>
                <Text style={{ fontSize: 20, color: colors.faint }}>›</Text>
              </Pressable>
            </Link>
          ))}
        </View>
      )}

      <Text style={[type.caption, { textAlign: 'center', paddingBottom: 8 }]}>{library.topics.length} topic{library.topics.length === 1 ? '' : 's'} · {total} resource{total === 1 ? '' : 's'} in your library</Text>
    </ScrollView>
  );
}


