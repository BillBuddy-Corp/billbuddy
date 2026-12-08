import { MaterialCommunityIcons } from '@expo/vector-icons';
import { useState } from 'react';
import { ActivityIndicator, Alert, Pressable, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { endSession } from '../api/keycloak';
import { useAuthStore } from '../store/authStore';
import { avatarColor } from '../utils/avatarColor';

// Logout does not navigate explicitly: clearSession() flips hasSession to false, which removes
// MainTabs from the root stack, and React Navigation falls back to the Login screen.
function PreferenceRow({
  icon,
  label,
  onPress,
  loading,
  destructive,
}: {
  icon: keyof typeof MaterialCommunityIcons.glyphMap;
  label: string;
  onPress: () => void;
  loading?: boolean;
  destructive?: boolean;
}) {
  return (
    <Pressable
      onPress={onPress}
      disabled={loading}
      className={`flex-row items-center border-b border-divider px-5 py-4 ${loading ? 'opacity-50' : ''}`}
    >
      <MaterialCommunityIcons name={icon} size={20} color={destructive ? '#F87171' : '#F5F5F7'} />
      <Text className={`ml-3 flex-1 text-sm font-medium ${destructive ? 'text-red-400' : 'text-ink'}`}>
        {label}
      </Text>
      {loading ? (
        <ActivityIndicator color="#9CA3AF" />
      ) : (
        <MaterialCommunityIcons name="chevron-right" size={20} color="#9CA3AF" />
      )}
    </Pressable>
  );
}

export function AccountScreen() {
  const user = useAuthStore((state) => state.user);
  const refreshToken = useAuthStore((state) => state.refreshToken);
  const clearSession = useAuthStore((state) => state.clearSession);
  const [loggingOut, setLoggingOut] = useState(false);

  const handleLogout = async () => {
    setLoggingOut(true);
    try {
      if (refreshToken) {
        await endSession(refreshToken);
      }
    } catch {
      // Best-effort: the user can still log out locally even if the
      // call to Keycloak fails (offline, expired token, etc).
    } finally {
      await clearSession();
      setLoggingOut(false);
    }
  };

  return (
    <SafeAreaView className="flex-1 bg-background">
      <View className="items-center border-b border-divider px-5 py-6">
        <View
          className="h-16 w-16 items-center justify-center rounded-full"
          style={{ backgroundColor: avatarColor(user?.userId ?? 0) }}
        >
          <Text className="text-2xl font-semibold text-white">
            {(user?.fullName ?? '?').charAt(0).toUpperCase()}
          </Text>
        </View>
        <View className="mt-3 flex-row items-center">
          <Text className="text-lg font-semibold text-ink">{user?.fullName ?? 'there'}</Text>
          <Pressable
            className="ml-2"
            onPress={() => Alert.alert('Coming soon', "Editing your profile isn't available yet.")}
          >
            <MaterialCommunityIcons name="pencil-outline" size={16} color="#9CA3AF" />
          </Pressable>
        </View>
        <Text className="mt-1 text-sm text-subtle">{user?.email}</Text>
      </View>

      <Text className="px-5 pb-2 pt-6 text-xs font-medium uppercase text-subtle">Preferences</Text>
      <PreferenceRow icon="logout" label="Log out" onPress={handleLogout} loading={loggingOut} destructive />
    </SafeAreaView>
  );
}
