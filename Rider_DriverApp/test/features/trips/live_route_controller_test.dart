import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_driverapp/features/trips/domain/route_info.dart';
import 'package:rider_driverapp/features/trips/presentation/live_route_controller.dart';

void main() {
  const driver = LatLng(12.9716, 77.5946);
  const pickup = LatLng(12.9352, 77.6245);
  const routed = RouteInfo(path: [driver, LatLng(12.95, 77.61), pickup], distanceKm: 5.2, durationMinutes: 14);

  late List<(LatLng, LatLng)> fetches;
  late int changes;
  late Object? Function() answer;

  LiveRouteController controller() => LiveRouteController(
        fetch: (from, to) async {
          fetches.add((from, to));
          final a = answer();
          if (a is Exception) throw a;
          return a as RouteInfo?;
        },
        onChanged: () => changes++,
      );

  setUp(() {
    fetches = [];
    changes = 0;
    answer = () => routed;
  });

  test('a straight line from the driver to the target until a route arrives', () {
    expect(controller().lineTo(driver, pickup), [driver, pickup]);
  });

  test('draws the routed path once fetched', () async {
    final c = controller();
    await c.update(driver, pickup);

    expect(fetches, [(driver, pickup)]);
    expect(changes, 1);
    expect(c.lineTo(driver, pickup), routed.path);
  });

  test('fetches again only after ~250 m of movement', () async {
    final c = controller();
    await c.update(driver, pickup);
    await c.update(const LatLng(12.9726, 77.5946), pickup); // ~110 m
    expect(fetches, hasLength(1));

    await c.update(const LatLng(12.9746, 77.5946), pickup); // ~330 m
    expect(fetches, hasLength(2));
  });

  test('a failed fetch keeps the last route', () async {
    final c = controller();
    await c.update(driver, pickup);
    answer = () => Exception('offline');
    await c.update(const LatLng(12.9800, 77.5946), pickup);

    expect(c.lineTo(driver, pickup), routed.path);
  });

  test('no target, no fetch', () async {
    await controller().update(driver, null);
    expect(fetches, isEmpty);
  });
}
