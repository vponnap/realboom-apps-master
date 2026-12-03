import { vi } from 'vitest';
import { GOOGLE_MAPS_READY_CALLBACK } from './admin-map.constants';
import { loadGoogleMaps, resetGoogleMapsLoaderForTests } from './google-maps-loader';

type GoogleWindow = Window & { google?: unknown; [GOOGLE_MAPS_READY_CALLBACK]?: () => void };
const win = window as GoogleWindow;

function scripts(): HTMLScriptElement[] {
  return Array.from(document.head.querySelectorAll<HTMLScriptElement>('script[src*="maps.googleapis.com"]'));
}

describe('loadGoogleMaps', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    resetGoogleMapsLoaderForTests();
    delete win.google;
    delete win[GOOGLE_MAPS_READY_CALLBACK];
    scripts().forEach((s) => s.remove());
  });

  afterEach(() => vi.useRealTimers());

  it('refuses a blank key without fetching anything', async () => {
    await expect(loadGoogleMaps('   ')).rejects.toThrow('No Google Maps key');
    expect(scripts()).toHaveLength(0);
  });

  it('adds one script with the key, the async loader and the ready callback', () => {
    void loadGoogleMaps(' my-key ').catch(() => undefined);

    const [script] = scripts();
    const url = new URL(script.src);
    expect(url.searchParams.get('key')).toBe('my-key');
    expect(url.searchParams.get('loading')).toBe('async');
    expect(url.searchParams.get('callback')).toBe(GOOGLE_MAPS_READY_CALLBACK);
  });

  it('shares one load between callers', () => {
    const first = loadGoogleMaps('k');
    const second = loadGoogleMaps('k');

    expect(second).toBe(first);
    expect(scripts()).toHaveLength(1);
    first.catch(() => undefined);
  });

  it('resolves with the API once Google calls back and its map library is ready', async () => {
    const importLibrary = vi.fn(() => Promise.resolve({}));
    const api = { maps: { Map: class {}, importLibrary } };
    const loaded = loadGoogleMaps('k');

    win.google = api;
    win[GOOGLE_MAPS_READY_CALLBACK]!();

    await expect(loaded).resolves.toBe(api);
    expect(importLibrary).toHaveBeenCalledWith('maps');
    expect(win[GOOGLE_MAPS_READY_CALLBACK]).toBeUndefined();
  });

  it('resolves at once when the API is already on the page', async () => {
    const api = { maps: { Map: class {} } };
    win.google = api;

    await expect(loadGoogleMaps('k')).resolves.toBe(api);
    expect(scripts()).toHaveLength(0);
  });

  it('resolves when Google offers no library loader to wait for', async () => {
    const api = { maps: { Map: class {} } };
    const loaded = loadGoogleMaps('k');

    win.google = api;
    win[GOOGLE_MAPS_READY_CALLBACK]!();

    await expect(loaded).resolves.toBe(api);
  });

  it('fails when the script cannot be fetched, and lets a later call try again', async () => {
    const loaded = loadGoogleMaps('k');
    scripts()[0].onerror!(new Event('error'));

    await expect(loaded).rejects.toThrow('could not be fetched');
    expect(scripts()).toHaveLength(0);

    void loadGoogleMaps('k').catch(() => undefined);
    expect(scripts()).toHaveLength(1);
  });

  it('fails when Google does not answer in time', async () => {
    const loaded = loadGoogleMaps('k', 1000);
    const assertion = expect(loaded).rejects.toThrow('did not load in time');

    await vi.advanceTimersByTimeAsync(1000);

    await assertion;
    expect(scripts()).toHaveLength(0);
  });

  it('fails when the callback arrives without any map classes', async () => {
    const loaded = loadGoogleMaps('k');

    win[GOOGLE_MAPS_READY_CALLBACK]!();

    await expect(loaded).rejects.toThrow('without its map classes');
  });

  it('fails when the map library cannot be loaded', async () => {
    const loaded = loadGoogleMaps('k');
    win.google = { maps: { importLibrary: () => Promise.reject(new Error('blocked')) } };

    win[GOOGLE_MAPS_READY_CALLBACK]!();

    await expect(loaded).rejects.toThrow('library could not be loaded');
  });
});
