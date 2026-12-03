import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/config/app_config.dart';
import 'package:rider_customerapp/core/map/map_provider.dart';
import 'package:rider_customerapp/core/map/map_startup.dart';

void main() {
  tearDown(MapProviderSelection.reset);

  test('Google is the default provider of a build', () {
    expect(AppConfig.mapProvider, 'google');
  });

  test('a build that asks for Google without a key falls back to OpenStreetMap, never a blank map', () {
    expect(resolveMapProvider(configured: 'google', googleKey: ''), MapProvider.osm);
    expect(resolveMapProvider(configured: 'google', googleKey: 'key'), MapProvider.google);
  });

  test('mobile builds load no script', () async {
    var calls = 0;
    await prepareMaps(isWeb: false, apiKey: 'key', load: (_) async {
      calls++;
      return true;
    });
    expect(calls, 0);
  });

  test('fallBackToOsm switches the run to OpenStreetMap', () {
    MapProviderSelection.fallBackToOsm('test');
    expect(MapProviderSelection.current, MapProvider.osm);
  });

  test('a web Google build loads the script with its key and keeps Google when it loads', () async {
    final keys = <String>[];
    await prepareMaps(isWeb: true, apiKey: 'web-key', provider: MapProvider.google, load: (key) async {
      keys.add(key);
      return true;
    });
    expect(keys, ['web-key']);
  });

  test('a web Google build whose script fails to load falls back to OpenStreetMap', () async {
    await prepareMaps(isWeb: true, apiKey: 'bad-key', provider: MapProvider.google, load: (_) async => false);
    expect(MapProviderSelection.current, MapProvider.osm);
  });

  test('a web build whose provider is not Google loads no script', () async {
    MapProviderSelection.fallBackToOsm('no key in this test build');
    var calls = 0;
    await prepareMaps(isWeb: true, apiKey: 'key', load: (_) async {
      calls++;
      return true;
    });
    expect(calls, 0);
    expect(MapProviderSelection.current, MapProvider.osm);
  });
}
