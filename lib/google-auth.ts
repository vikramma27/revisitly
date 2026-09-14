import * as WebBrowser from 'expo-web-browser';
import Constants from 'expo-constants';
import { useAuthRequest, makeRedirectUri, ResponseType } from 'expo-auth-session';

WebBrowser.maybeCompleteAuthSession();

const discovery = {
  authorizationEndpoint: 'https://accounts.google.com/o/oauth2/v2/auth',
  tokenEndpoint: 'https://oauth2.googleapis.com/token',
};

// In Expo Go the redirect goes through Expo's auth proxy; in a dev client or
// production Android build it goes to the revisitly:// scheme.
const isExpoGo = Constants.appOwnership === 'expo';

export function useGoogleAuth() {
  const webClientId = process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID ?? '';
  const androidClientId = process.env.EXPO_PUBLIC_GOOGLE_ANDROID_CLIENT_ID ?? '';
  const clientId = isExpoGo ? webClientId : androidClientId || webClientId;
  const redirectUri = makeRedirectUri({ scheme: 'revisitly', useProxy: isExpoGo });
  const [request, response, promptAsync] = useAuthRequest({
    clientId,
    redirectUri,
    responseType: ResponseType.Token,
    scopes: ['openid', 'profile', 'email', 'https://www.googleapis.com/auth/drive.appdata'],
  }, discovery);
  return { request, response, promptAsync, redirectUri, clientId };
}

