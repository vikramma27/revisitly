import React, { useState } from 'react';
import { Alert, Pressable, ScrollView, Text, TextInput, View } from 'react-native';
import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import { colors, radii, type } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { PrimaryButton } from '@/components/PrimaryButton';
import { EmptyState } from '@/components/EmptyState';
import { Chip } from '@/components/Chip';
import { ResourceCard } from '@/components/ResourceCard';
import { useApp } from '@/lib/provider';
import type { ResourceKind } from '@/types/models';

const KINDS: ResourceKind[] = ['link', 'pdf', 'spreadsheet', 'file'];
const inputStyle = { backgroundColor: colors.soft, borderRadius: radii.sm, padding: 14, fontSize: 15, color: colors.ink } as const;

/** The topic's home: its resources, plus a composer that saves in seconds. */
export default function TopicScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const router = useRouter();
  const { library, addResource, updateTopic, deleteTopic, updateResourceStatus } = useApp();
  const topic = library.topics.find(t => t.id === id);

  const [title, setTitle] = useState('');
  const [url, setUrl] = useState('');
  const [note, setNote] = useState('');
  const [kind, setKind] = useState<ResourceKind>('link');
  const [composerOpen, setComposerOpen] = useState(false);
  const [renaming, setRenaming] = useState(false);
  const [renameValue, setRenameValue] = useState('');

  if (!topic) {
    return (
      <View style={{ flex: 1, backgroundColor: colors.canvas, padding: 24, gap: 10 }}>
        <Stack.Screen options={{ headerShown: true, title: 'Not found', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} />
        <Text style={type.title}>This topic no longer exists.</Text>
        <Text style={type.caption}>It may have been deleted. Everything else in your library is untouched.</Text>
      </View>
    );
  }

  const canSave = title.trim().length > 0;

  const save = () => {
    if (!canSave) return;
    const looksLikeUrl = /^https?:\/\/|www\./i.test(url.trim());
    addResource(topic.id, {
      title: title.trim(),
      url: url.trim() || undefined,
      kind: url.trim() && looksLikeUrl ? 'link' : kind,
      status: 'unread',
      tags: [],
      note: note.trim() || undefined,
    });
    setTitle(''); setUrl(''); setNote(''); setComposerOpen(false);
  };

  const confirmDeleteTopic = () =>
    Alert.alert('Delete topic', `Delete “${topic.title}” and its ${topic.resources.length} resource${topic.resources.length === 1 ? '' : 's'}? This cannot be undone.`, [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Delete topic', style: 'destructive', onPress: () => { deleteTopic(topic.id); router.back(); } },
    ]);

  const saveRename = () => {
    const v = renameValue.trim();
    if (v && v !== topic.title) updateTopic(topic.id, { title: v });
    setRenaming(false);
  };

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 16, maxWidth: 880, width: '100%', alignSelf: 'center' }}>
      <Stack.Screen options={{ headerShown: true, title: '', headerBackTitle: 'Library', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} />

      <View style={{ gap: 8 }}>
        <View style={{ width: 40, height: 4, borderRadius: 2, backgroundColor: topic.color }} />
        {renaming ? (
          <View style={{ flexDirection: 'row', gap: 8, alignItems: 'center' }}>
            <TextInput value={renameValue} onChangeText={setRenameValue} autoFocus style={[inputStyle, { flex: 1, backgroundColor: colors.paper, borderWidth: 1, borderColor: colors.accent, fontSize: 24, fontWeight: '800' }]} onSubmitEditing={saveRename} />
            <Pressable onPress={saveRename} accessibilityRole="button" accessibilityLabel="Save topic name" hitSlop={8}>
              <Text style={{ color: colors.accent, fontWeight: '700', fontSize: 15 }}>Save</Text>
            </Pressable>
          </View>
        ) : (
          <Text selectable style={type.display}>{topic.title}</Text>
        )}
        <Text style={type.caption}>
          {topic.resources.length === 0 ? 'No resources yet' : `${topic.resources.length} resource${topic.resources.length === 1 ? '' : 's'}`}
        </Text>
      </View>

      {/* Composer — saving to this topic takes seconds */}
      <Surface style={{ gap: 12 }}>
        {composerOpen || topic.resources.length === 0 ? (
          <>
            <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
              <Text style={type.heading}>Add to this topic</Text>
              {topic.resources.length > 0 ? (
                <Pressable onPress={() => setComposerOpen(false)} accessibilityRole="button" accessibilityLabel="Close composer" hitSlop={12}>
                  <Text style={{ color: colors.accent, fontWeight: '700', fontSize: 14 }}>Close</Text>
                </Pressable>
              ) : null}
            </View>
            <TextInput value={title} onChangeText={setTitle} placeholder="Title" placeholderTextColor={colors.faint} style={inputStyle} />
            <TextInput value={url} onChangeText={setUrl} placeholder="URL — optional" placeholderTextColor={colors.faint} autoCapitalize="none" keyboardType="url" style={inputStyle} />
            <TextInput value={note} onChangeText={setNote} placeholder="Why is this worth revisiting? — optional" placeholderTextColor={colors.faint} multiline style={[inputStyle, { minHeight: 76, textAlignVertical: 'top' }]} />
            <View style={{ flexDirection: 'row', gap: 6, flexWrap: 'wrap' }}>
              {KINDS.map(k => (
                <Chip key={k} label={k} selected={kind === k} onPress={() => setKind(k)} />
              ))}
            </View>
            <PrimaryButton variant="accent" onPress={save} disabled={!canSave}>
              {canSave ? 'Save to this topic' : 'Give it a title'}
            </PrimaryButton>
          </>
        ) : (
          <Pressable
            onPress={() => setComposerOpen(true)}
            accessibilityRole="button"
            accessibilityLabel={`Add a resource to ${topic.title}`}
            style={({ pressed }) => ({ flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 6, opacity: pressed ? 0.8 : 1 })}
          >
            <View style={{ width: 36, height: 36, borderRadius: radii.sm, backgroundColor: colors.accentSoft, alignItems: 'center', justifyContent: 'center' }}>
              <Text style={{ color: colors.accent, fontSize: 20, fontWeight: '700', marginTop: -3 }}>+</Text>
            </View>
            <View style={{ flex: 1 }}>
              <Text style={{ ...type.heading, fontSize: 15 }}>Add to {topic.title}</Text>
              <Text style={type.caption}>A title is enough — takes seconds.</Text>
            </View>
          </Pressable>
        )}
      </Surface>

      {/* Resources — divider list, no nested cards */}
      {topic.resources.length === 0 ? (
        <EmptyState title="Nothing saved here yet" detail="Paste a link or write a title above — it joins this topic immediately." />
      ) : (
        <Surface style={{ paddingVertical: 2, paddingHorizontal: 16 }}>
          {topic.resources.map(r => (
            <ResourceCard key={r.id} resource={r} onStatus={s => updateResourceStatus(topic.id, r.id, s)} />
          ))}
        </Surface>
      )}

      <View style={{ flexDirection: 'row', gap: 14, paddingTop: 4 }}>
        <Pressable
          onPress={() => { setRenameValue(topic.title); setRenaming(true); }}
          accessibilityRole="button"
          accessibilityLabel="Rename topic"
          style={({ pressed }) => ({ minHeight: 44, justifyContent: 'center', paddingHorizontal: 8, opacity: pressed ? 0.7 : 1 })}
        >
          <Text style={{ color: colors.muted, fontWeight: '600', fontSize: 14 }}>Rename topic</Text>
        </Pressable>
        <Pressable
          onPress={confirmDeleteTopic}
          accessibilityRole="button"
          accessibilityLabel="Delete topic"
          style={({ pressed }) => ({ minHeight: 44, justifyContent: 'center', paddingHorizontal: 8, opacity: pressed ? 0.7 : 1 })}
        >
          <Text style={{ color: colors.danger, fontWeight: '600', fontSize: 14 }}>Delete topic</Text>
        </Pressable>
      </View>
    </ScrollView>
  );
}

