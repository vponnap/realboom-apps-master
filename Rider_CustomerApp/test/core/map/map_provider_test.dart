import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/map/map_provider.dart';

void main() {
  group('resolveMapProvider', () {
    test('draws OpenStreetMap when nothing is configured', () {
      final reasons = <String>[];

      final provider = resolveMapProvider(configured: '', googleKey: '', onFallback: reasons.add);

      expect(provider, MapProvider.osm);
      expect(reasons, isEmpty);
    });

    test('draws OpenStreetMap when the build asks for it, even with a Google key', () {
      final reasons = <String>[];

      final provider = resolveMapProvider(configured: 'osm', googleKey: 'key', onFallback: reasons.add);

      expect(provider, MapProvider.osm);
      expect(reasons, isEmpty);
    });

    test('draws Google Maps when the build asks for it and a key was supplied', () {
      final provider = resolveMapProvider(configured: 'google', googleKey: 'AIza-test');

      expect(provider, MapProvider.google);
    });

    test('is not case or space sensitive', () {
      expect(resolveMapProvider(configured: '  Google ', googleKey: 'k'), MapProvider.google);
      expect(resolveMapProvider(configured: 'OSM', googleKey: ''), MapProvider.osm);
    });

    test('falls back to OpenStreetMap, and says why, when Google is asked for without a key', () {
      final reasons = <String>[];

      final provider = resolveMapProvider(configured: 'google', googleKey: '   ', onFallback: reasons.add);

      expect(provider, MapProvider.osm);
      expect(reasons, hasLength(1));
      expect(reasons.single, contains('GOOGLE_MAPS_API_KEY'));
    });

    test('falls back to OpenStreetMap for a value it does not know', () {
      final reasons = <String>[];

      final provider = resolveMapProvider(configured: 'mapbox', googleKey: 'k', onFallback: reasons.add);

      expect(provider, MapProvider.osm);
      expect(reasons.single, contains('mapbox'));
    });
  });

  group('MapProviderSelection', () {
    tearDown(MapProviderSelection.reset);

    test('works the provider out once and keeps it', () {
      final first = MapProviderSelection.current;

      expect(MapProviderSelection.current, same(first));
      // A test run has no --dart-define, so the build defaults apply.
      expect(first, MapProvider.osm);
    });
  });
}
