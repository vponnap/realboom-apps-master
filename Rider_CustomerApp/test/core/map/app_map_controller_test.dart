import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_customerapp/core/map/app_map_controller.dart';
import 'package:rider_customerapp/core/map/map_constants.dart';

void main() {
  const point = LatLng(12.97, 77.59);

  test('does nothing before a map is attached and ready', () {
    final controller = AppMapController();
    var moves = 0;

    controller.moveTo(point, 15);
    controller.attach((_, __) => moves++);
    controller.moveTo(point, 15);

    expect(controller.isReady, isFalse);
    expect(moves, 0);
  });

  test('moves the map once it is ready', () {
    final controller = AppMapController();
    final moves = <(LatLng, double)>[];
    controller.attach((p, z) => moves.add((p, z)));

    controller.markReady();
    controller.moveTo(point, 17);

    expect(controller.isReady, isTrue);
    expect(moves, [(point, 17.0)]);
  });

  test('follows at the default zoom when none is given', () {
    final controller = AppMapController();
    final moves = <(LatLng, double)>[];
    controller.attach((p, z) => moves.add((p, z)));
    controller.markReady();

    controller.moveTo(point);

    expect(moves.single.$2, MapConstants.defaultFollowZoom);
  });

  test('stops moving, and is no longer ready, once the map is gone', () {
    final controller = AppMapController();
    var moves = 0;
    controller.attach((_, __) => moves++);
    controller.markReady();

    controller.detach();
    controller.moveTo(point, 15);

    expect(controller.isReady, isFalse);
    expect(moves, 0);
  });

  test('is ready for the next map only after that map says so', () {
    final controller = AppMapController();
    controller.attach((_, __) {});
    controller.markReady();
    controller.detach();

    controller.attach((_, __) {});

    expect(controller.isReady, isFalse);
  });
}
