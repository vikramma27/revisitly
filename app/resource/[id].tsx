import React, { useState } from 'react';
import { Alert, Linking, Pressable, ScrollView, Text, TextInput, View } from 'react-native';
import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import { colors } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { PrimaryButton } from '@/components/PrimaryButton';
import { useApp } from '@/lib/provider';
import type { ResourceKind, ResourceStatus } from '@/types/models';

const KINDS: ResourceKind[] = ['link', 'pdf', 'spreadsheet', 'file'];

export default function ResourceScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const router = useRouter();
  const { library, updateResource, deleteResource } = useApp();

  const found = (() => {
    for (const t of library.topics) {
      const r = t.resources.find(x => x.id === id);
      if (r) return { topic: t, resource: r };
    }
    return null;
  })();

  const [title, setTitle] = useState(found?.resource.title ?? '');
  const [url, setUrl] = useState(found?.resource.url ?? '');
  const [note, setNote] = useState(found?.resource.note ?? '');
  const [tags, setTags] = useState((found?.resource.tags ?? []).join(', '));
  const [kind, setKind] = useState<ResourceKind>(found?.resource.kind ?? 'link');

  if (!found) {
    return (
      <View style={{ flex: 1, backgroundColor: colors.canvas, padding: 24, gap: 10 }}>
        <Stack.Screen options={{ headerShown: true, title: 'Not found', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} />
        <Text style={{ fontSize: 22, fontWeight: '900' }}>This resource no longer exists.</Text>
        <Text style={{ color: colors.muted }}>It may have been deleted on another device.</Text>
      </View>
    );
  }

  const { topic, resource } = found;
  const dirty = title !== resource.title || url !== (resource.url ?? '') || note !== (resource.note ?? '') || tags !== resource.tags.join(', ') || kind !== resource.kind;

  const save = () => {
    if (!title.trim()) return;
    updateResource(topic.id, resource.id, {
      title: title.trim(),
      url: url.trim() || undefined,
      note: note.trim() || undefined,
      kind,
      tags: tags.split(',').map(t => t.trim()).filter(Boolean),
    });
    router.back();
  };

  const confirmDelete = () =>
    Alert.alert('Delete resource', `Remove “${resource.title}” from ${topic.title}?`, [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Delete', style: 'destructive', onPress: () => { deleteResource(topic.id, resource.id); router.back(); } },
    ]);

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 16, maxWidth: 700, width: '100%', alignSelf: 'center' }}>
      <Stack.Screen options={{ headerShown: true, title: topic.title, headerBackTitle: 'Back', headerStyle: { backgroundColor: colors.canvas }, headerShadowVisible: false }} />
      <View style={{ gap: 4 }}>
        <Text style={{ color: colors.muted, fontSize: 12, letterSpacing: 2 }}>SAVED {new Date(resource.createdAt).toLocaleDateString()}</Text>
        <Text selectable style={{ fontSize: 30, fontWeight: '900', color: colors.ink }}>{resource.title}</Text>
        {resource.dirty && <Text style={{ color: colors.amber, fontSize: 12, fontWeight: '700' }}>Local change — waiting to sync</Text>}
      </View>

      {resource.url ? (
        <Pressable onPress={() => Linking.openURL(resource.url!)} accessibilityRole="link" style={{ paddingVertical: 8 }}>
          <Text style={{ color: colors.accent, fontWeight: '700' }} numberOfLines={1}>{resource.url}</Text>
        </Pressable>
      ) : null}

      <Surface style={{ gap: 12 }}>
        <Text style={{ fontWeight: '900', fontSize: 17 }}>Edit</Text>
        <TextInput value={title} onChangeText={setTitle} placeholder="Title" placeholderTextColor="#99958C" style={{ backgroundColor: colors.canvas, borderRadius: 13, padding: 14 }} />
        <TextInput value={url} onChangeText={setUrl} placeholder="URL" placeholderTextColor="#99958C" autoCapitalize="none" style={{ backgroundColor: colors.canvas, borderRadius: 13, padding: 14 }} />
        <TextInput value={tags} onChangeText={setTags} placeholder="Tags, comma separated" placeholderTextColor="#99958C" autoCapitalize="none" style={{ backgroundColor: colors.canvas, borderRadius: 13, padding: 14 }} />
        <TextInput value={note} onChangeText={setNote} placeholder="Note" placeholderTextColor="#99958C" multiline style={{ backgroundColor: colors.canvas, borderRadius: 13, padding: 14, minHeight: 90, textAlignVertical: 'top' }} />
        <View style={{ flexDirection: 'row', gap: 8, flexWrap: 'wrap' }}>
          {KINDS.map(k => (
            <Pressable key={k} onPress={() => setKind(k)} accessibilityRole="button" style={{ paddingVertical: 9, paddingHorizontal: 12, borderRadius: 11, backgroundColor: kind === k ? colors.ink : colors.canvas }}>
              <Text style={{ color: kind === k ? '#fff' : colors.muted, fontWeight: '800', fontSize: 13 }}>{k}</Text>
            </Pressable>
          ))}
        </View>
        <Text style={{ color: colors.muted, fontSize: 12 }}>Status</Text>
        <View style={{ flexDirection: 'row', gap: 8 }}>
          {(['unread', 'reading', 'done'] as ResourceStatus[]).map(s => (
            <Pressable key={s} onPress={() => updateResource(topic.id, resource.id, { status: s })} accessibilityRole="button" style={{ paddingVertical: 9, paddingHorizontal: 12, borderRadius: 11, backgroundColor: resource.status === s ? colors.accentSoft : colors.canvas }}>
              <Text style={{ fontWeight: '700', color: resource.status === s ? colors.accent : colors.muted, fontSize: 13 }}>{s === 'unread' ? 'Later' : s === 'reading' ? 'Reading' : 'Done'}</Text>
            </Pressable>
          ))}
        </View>
      </Surface>

      <PrimaryButton onPress={save} disabled={!dirty || !title.trim()} style={{ opacity: !dirty || !title.trim() ? 0.5 : 1 }}>
        {dirty ? 'Save changes' : 'No changes'}
      </PrimaryButton>
      <Pressable onPress={confirmDelete} accessibilityRole="button" accessibilityLabel="Delete this resource" style={{ minHeight: 44, alignItems: 'center', justifyContent: 'center' }}>
        <Text style={{ color: colors.danger, fontWeight: '800' }}>Delete resource</Text>
      </Pressable>
    </ScrollView>
  );
}

