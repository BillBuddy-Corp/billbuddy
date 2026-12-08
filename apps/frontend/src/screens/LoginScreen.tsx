import { RouteProp, useNavigation, useRoute } from '@react-navigation/native';
import { NativeStackNavigationProp } from '@react-navigation/native-stack';
import { useState } from 'react';
import { Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { joinViaInvite } from '../api/invites';
import { signIn } from '../api/keycloak';
import { Button } from '../components/atoms/Button';
import { Logo } from '../components/atoms/Logo';
import { RootStackParamList } from '../navigation/RootNavigator';
import { useAuthStore } from '../store/authStore';
import { getErrorMessage } from '../utils/errors';

type Navigation = NativeStackNavigationProp<RootStackParamList, 'Login'>;
type Route = RouteProp<RootStackParamList, 'Login'>;

export function LoginScreen() {
  const navigation = useNavigation<Navigation>();
  const route = useRoute<Route>();
  const pendingToken = route.params?.token;
  const setSession = useAuthStore((state) => state.setSession);

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState<'login' | 'register' | null>(null);

  const handleSignIn = async (mode: 'login' | 'register') => {
    setError(null);
    setBusy(mode);
    try {
      const tokens = await signIn(mode);
      if (!tokens) {
        return;
      }
      await setSession(tokens);

      if (pendingToken) {
        try {
          const joined = await joinViaInvite(pendingToken);
          navigation.reset({ index: 0, routes: [{ name: 'GroupDetail', params: { groupId: joined.groupId } }] });
          return;
        } catch {
          // This screen unmounts as soon as the session exists, so there is nowhere to show the
          // error: fall through to the normal destination.
        }
      }
      navigation.reset({ index: 0, routes: [{ name: 'MainTabs' }] });
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(null);
    }
  };

  return (
    <SafeAreaView className="flex-1 items-center justify-center bg-background px-6">
      <Logo />
      <Text className="mt-4 text-2xl font-semibold text-ink">BillBuddy</Text>
      <Text className="mt-2 text-center text-sm text-subtle">Split expenses with your group</Text>

      <View className="mt-10 w-full max-w-xs">
        {error ? <Text className="mb-3 text-center text-sm text-red-400">{error}</Text> : null}
        <View className="mb-3">
          <Button label="Log in" onPress={() => handleSignIn('login')} loading={busy === 'login'} />
        </View>
        <Button
          label="Create account"
          variant="secondary"
          onPress={() => handleSignIn('register')}
          loading={busy === 'register'}
        />
      </View>
    </SafeAreaView>
  );
}
