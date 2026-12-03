import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_driverapp/core/map/map_models.dart';
import 'package:rider_driverapp/core/map/map_utils.dart';

void main() {
  group('AppMapController', () {
    test('is not ready, and ignores a move, until a map attaches', () {
      final controller = AppMapController();

      expect(controller.isReady, isFalse);
      controller.moveTo(const LatLng(1, 2), 10);
    });

    test('passes a move to the attached map', () {
      final controller = AppMapController();
      LatLng? movedTo;
      double? zoom;
      controller.attach((point, z) {
        movedTo = point;
        zoom = z;
      });

      controller.moveTo(const LatLng(12.97, 77.59), 15.5);

      expect(controller.isReady, isTrue);
      expect(movedTo, const LatLng(12.97, 77.59));
      expect(zoom, 15.5);
    });

    test('stops moving once the map detaches', () {
      final controller = AppMapController();
      var moves = 0;
      controller.attach((_, __) => moves++);

      controller.detach();
      controller.moveTo(const LatLng(1, 2), 10);

      expect(controller.isReady, isFalse);
      expect(moves, 0);
    });

    test('follows the newest map when attached again', () {
      final controller = AppMapController();
      var first = 0, second = 0;
      controller.attach((_, __) => first++);
      controller.attach((_, __) => second++);

      controller.moveTo(const LatLng(1, 2), 10);

      expect(first, 0);
      expect(second, 1);
    });
  });

  group('AppMapMarker and AppMapPolyline', () {
    test('a marker defaults to a 40 pixel pin without a widget', () {
      const marker = AppMapMarker(id: 'pickup', point: LatLng(1, 2), color: Color(0xFF00FF00));

      expect(marker.size, 40);
      expect(marker.child, isNull);
    });

    test('a line defaults to a 4 pixel width', () {
      const line = AppMapPolyline(points: [LatLng(1, 2), LatLng(3, 4)], color: Color(0xFF0000FF));

      expect(line.width, 4);
    });
  });

  group('map helpers', () {
    test('the pin hue follows the colour', () {
      expect(markerHueOf(const Color(0xFFFF0000)), closeTo(0, 0.001));
      expect(markerHueOf(const Color(0xFF00FF00)), closeTo(120, 0.001));
      expect(markerHueOf(const Color(0xFF0000FF)), closeTo(240, 0.001));
    });

    test('the corners hold every point', () {
      final corners = cornersOf(const [LatLng(12.9, 77.5), LatLng(13.1, 77.4), LatLng(13.0, 77.7)])!;

      expect(corners.southWest, const LatLng(12.9, 77.4));
      expect(corners.northEast, const LatLng(13.1, 77.7));
    });

    test('a single point is its own box', () {
      final corners = cornersOf(const [LatLng(1, 2)])!;

      expect(corners.southWest, const LatLng(1, 2));
      expect(corners.northEast, const LatLng(1, 2));
    });

    test('there are no corners and no centre without points', () {
      expect(cornersOf(const []), isNull);
      expect(centerOf(const []), isNull);
    });

    test('the centre is the middle of the box', () {
      final centre = centerOf(const [LatLng(10, 20), LatLng(14, 28)])!;

      expect(centre.latitude, closeTo(12, 1e-9));
      expect(centre.longitude, closeTo(24, 1e-9));
    });
  });
}
