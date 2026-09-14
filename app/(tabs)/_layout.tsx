import React from 'react';
import { Tabs } from 'expo-router';
export default function TabLayout() {
  return <Tabs screenOptions={{ headerShown: false, tabBarActiveTintColor: '#2F6B52', tabBarInactiveTintColor: '#8A877F', tabBarStyle: { backgroundColor: '#FFFDF8', borderTopColor: '#E5E0D6', height: 68, paddingBottom: 10, paddingTop: 8 }, tabBarLabelStyle: { fontSize: 11, fontWeight: '700' } }}>
    <Tabs.Screen name="index" options={{ title: 'Library' }} />
    <Tabs.Screen name="review" options={{ title: 'Revisit' }} />
    <Tabs.Screen name="add" options={{ title: 'Add' }} />
    <Tabs.Screen name="settings" options={{ title: 'Settings' }} />
  </Tabs>;
}
