import React, { useState } from 'react';
import { ScrollView, Text, TextInput, View } from 'react-native';
import { Link } from 'expo-router';
import { colors, radii, type } from '@/constants/theme';
import { Surface } from '@/components/Surface';
import { ScreenHeader } from '@/components/ScreenHeader';
import { PrimaryButton } from '@/components/PrimaryButton';
import { Chip } from '@/components/Chip';
import { EmptyState } from '@/components/EmptyState';
import { useApp } from '@/lib/provider';
import type { ResourceKind } from '@/types/models';

const inputStyle = { backgroundColor: colors.soft, borderRadius: radii.sm, padding: 14, fontSize: 15, color: colors.ink } as const;

export default function AddScreen() {
  const { library, addResource } = useApp();
  const [topicId, setTopicId] = useState(library.topics[0]?.id ?? '');
  const [title, setTitle] = useState('');
  const [url, setUrl] = useState('');
  const [kind, setKind] = useState<ResourceKind>('link');
  const [note, setNote] = useState('');

  const save = () => {
    if (!topicId || !title.trim()) return;
    const looksLikeUrl = /^https?:\/\/|www\./i.test(url.trim());
    addResource(topicId, {
      title: title.trim(),
      url: url.trim() || undefined,
      kind: url.trim() && looksLikeUrl ? 'link' : kind,
      status: 'unread',
      tags: [],
      note: note.trim() || undefined,
    });
    setTitle(''); setUrl(''); setNote('');
  };

  if (library.topics.length === 0) {
    return (
      <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, maxWidth: 700, width: '100%', alignSelf: 'center' }}>
        <ScreenHeader eyebrow="Add resource" title="Save it before you forget it." />
        <Surface>
          <EmptyState
            title="First, create a topic"
            detail="A resource needs somewhere to live. Name one subject on the Library tab — then come straight back."
            action={<Link href="/(tabs)" asChild><Text style={{ color: colors.accent, fontWeight: '700', fontSize: 15, marginTop: 6 }}>Go to Library</Text></Link>}
          />
        </Surface>
      </ScrollView>
    );
  }

  return (
    <ScrollView contentInsetAdjustmentBehavior="automatic" contentContainerStyle={{ padding: 20, gap: 16, maxWidth: 700, width: '100%', alignSelf: 'center' }}>
      <ScreenHeader eyebrow="Add resource" title="Save it before you forget it." caption="A title is required. Everything else is optional and editable later." />
      <Surface style={{ gap: 14 }}>
        <View style={{ gap: 10 }}>
          <Text style={type.heading}>Where should it live?</Text>
          <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 7 }}>
            {library.topics.map(t => (
              <Chip key={t.id} label={t.title} selected={topicId === t.id} onPress={() => setTopicId(t.id)} accessibilityLabel={`Save into topic ${t.title}`} />
            ))}
          </View>
        </View>
        <View style={{ gap: 10 }}>
          <Text style={type.heading}>Type</Text>
          <View style={{ flexDirection: 'row', gap: 7, flexWrap: 'wrap' }}>
            {(['link', 'pdf', 'spreadsheet', 'file'] as ResourceKind[]).map(k => (
              <Chip key={k} label={k} selected={kind === k} onPress={() => setKind(k)} accessibilityLabel={`Type ${k}`} />
            ))}
          </View>
        </View>
        <TextInput value={title} onChangeText={setTitle} placeholder="Title" placeholderTextColor={colors.faint} style={inputStyle} />
        <TextInput value={url} onChangeText={setUrl} placeholder="URL — optional" placeholderTextColor={colors.faint} autoCapitalize="none" keyboardType="url" style={inputStyle} />
        <TextInput value={note} onChangeText={setNote} placeholder="Why is this worth revisiting? — optional" placeholderTextColor={colors.faint} multiline style={[inputStyle, { minHeight: 88, textAlignVertical: 'top' }]} />
        <PrimaryButton variant="accent" onPress={save} disabled={!title.trim()}>
          {title.trim() ? 'Save resource' : 'Give it a title'}
        </PrimaryButton>
      </Surface>
      <Text style={[type.caption, { textAlign: 'center', paddingBottom: 8 }]}>Tip: you can also add resources directly inside any topic.</Text>
    </ScrollView>
  );
}

