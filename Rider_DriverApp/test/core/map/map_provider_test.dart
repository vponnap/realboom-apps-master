import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/map/app_map.dart';
import 'package:rider_driverapp/core/map/google_app_map.dart';
import 'package:rider_driverapp/core/map/map_models.dart';
import 'package:rider_driverapp/core/map/map_provider.dart';
import 'package:rider_driverapp/core/map/osm_app_map.dart';

void main() {
  setUp(MapProviderResolver.resetForTests);

  group('MapProviderResolver.resolve', () {
    test('uses OpenStreetMap by default', () {
      expect(MapProviderResolver.resolve(configured: 'osm', googleKey: ''), MapProvider.osm);
      expect(MapProviderResolver.resolve(configured: '', googleKey: 'key'), MapProvider.osm);
    });

    test('uses OpenStreetMap for an unknown provider name, even with a key', () {
      expect(MapProviderResolver.resolve(configured: 'mapbox', googleKey: 'key'), MapProvider.osm);
    });

    test('uses Google when it is asked for and a key is supplied, ignoring case and spaces', () {
      expect(MapProviderResolver.resolve(configured: 'google', googleKey: 'key'), MapProvider.google);
      expect(MapProviderResolver.resolve(configured: ' Google ', googleKey: ' key '), MapProvider.google);
    });

    test('falls back to OpenStreetMap when Google is asked for without a key, and says so once', () {
      final messages = <String>[];

      expect(MapProviderResolver.resolve(configured: 'google', googleKey: '', log: messages.add), MapProvider.osm);
      expect(MapProviderResolver.resolve(configured: 'google', googleKey: '  ', log: messages.add), MapProvider.osm);

      expect(messages, hasLength(1));
      expect(messages.single, contains('GOOGLE_MAPS_API_KEY'));
    });

    test('says it every time when asked not to warn once', () {
      final messages = <String>[];

      MapProviderResolver.resolve(configured: 'google', googleKey: '', log: messages.add, warnOnce: false);
      MapProviderResolver.resolve(configured: 'google', googleKey: '', log: messages.add, warnOnce: false);

      expect(messages, hasLength(2));
    });

    test('does not warn when OpenStreetMap was asked for', () {
      final messages = <String>[];

      MapProviderResolver.resolve(configured: 'osm', googleKey: '', log: messages.add);

      expect(messages, isEmpty);
    });
  });

  test('the build without flags draws OpenStreetMap', () {
    // No --dart-define in tests: MAP_PROVIDER defaults to osm.
    expect(MapProviderResolver.current, MapProvider.osm);
  });

  group('AppMap picks its implementation', () {
    Future<Widget> built(WidgetTester tester, AppMap map) async {
      late Widget result;
      await tester.pumpWidget(MaterialApp(
        home: Builder(builder: (context) {
          // The implementation is created but never mounted: no tiles are fetched, no platform view is needed.
          result = map.build(context);
          return const SizedBox();
        }),
      ));
      return result;
    }

    testWidgets('OpenStreetMap implementation for the osm provider', (tester) async {
      final widget = await built(tester, const AppMap(providerOverride: MapProvider.osm));

      expect(widget, isA<OsmAppMap>());
    });

    testWidgets('Google implementation for the google provider', (tester) async {
      final widget = await built(tester, const AppMap(providerOverride: MapProvider.google));

      expect(widget, isA<GoogleAppMap>());
    });

    testWidgets('the build default (osm) when no provider is forced', (tester) async {
      final widget = await built(tester, const AppMap());

      expect(widget, isA<OsmAppMap>());
    });

    testWidgets('hands every input to the implementation', (tester) async {
      final controller = AppMapController();
      final widget = await built(
        tester,
        AppMap(
          providerOverride: MapProvider.osm,
          controller: controller,
          interaction: AppMapInteraction.none,
          fitPadding: 12,
        ),
      ) as OsmAppMap;

      expect(widget.controller, same(controller));
      expect(widget.interaction, AppMapInteraction.none);
      expect(widget.fitPadding, 12);
    });
  });
}
