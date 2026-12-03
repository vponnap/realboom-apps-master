import { GOOGLE_MAPS_LOAD_TIMEOUT_MS, GOOGLE_MAPS_READY_CALLBACK, GOOGLE_MAPS_SCRIPT_URL } from './admin-map.constants';
import { GoogleMapsApi } from './google-maps.types';

type GoogleWindow = Window & {
  google?: GoogleMapsApi;
  [GOOGLE_MAPS_READY_CALLBACK]?: () => void;
};

let loading: Promise<GoogleMapsApi> | null = null;

/**
 * Loads the Google Maps JavaScript API once per page and resolves with it. Later calls share the first one.
 * Rejects when the script cannot be fetched, when it does not answer in time, or when the key is blank; the caller then
 * falls back to OpenStreetMap, so a missing or blocked key never leaves a blank map.
 */
export function loadGoogleMaps(apiKey: string, timeoutMs: number = GOOGLE_MAPS_LOAD_TIMEOUT_MS): Promise<GoogleMapsApi> {
  const win = window as GoogleWindow;
  if (win.google?.maps?.Map) {
    return Promise.resolve(win.google);
  }
  if (loading) {
    return loading;
  }
  if (!apiKey.trim()) {
    return Promise.reject(new Error('No Google Maps key is configured'));
  }

  loading = new Promise<GoogleMapsApi>((resolve, reject) => {
    const script = document.createElement('script');
    const fail = (reason: string): void => {
      window.clearTimeout(timer);
      delete win[GOOGLE_MAPS_READY_CALLBACK];
      script.remove();
      loading = null;
      reject(new Error(reason));
    };
    const timer = window.setTimeout(() => fail('Google Maps did not load in time'), timeoutMs);

    win[GOOGLE_MAPS_READY_CALLBACK] = () => {
      const api = win.google;
      if (!api?.maps) {
        fail('Google Maps loaded without its map classes');
        return;
      }
      // With loading=async the classes are fetched on demand; asking for the "maps" library also fills google.maps.Map.
      const ready = api.maps.importLibrary ? api.maps.importLibrary('maps') : Promise.resolve();
      ready.then(
        () => {
          window.clearTimeout(timer);
          delete win[GOOGLE_MAPS_READY_CALLBACK];
          resolve(api);
        },
        () => fail('Google Maps library could not be loaded'),
      );
    };

    const params = new URLSearchParams({
      key: apiKey.trim(),
      loading: 'async',
      v: 'weekly',
      callback: GOOGLE_MAPS_READY_CALLBACK,
    });
    script.src = `${GOOGLE_MAPS_SCRIPT_URL}?${params.toString()}`;
    script.async = true;
    script.onerror = () => fail('Google Maps script could not be fetched');
    document.head.appendChild(script);
  });
  return loading;
}

/** Forgets a finished or failed load. For tests only. */
export function resetGoogleMapsLoaderForTests(): void {
  loading = null;
}
