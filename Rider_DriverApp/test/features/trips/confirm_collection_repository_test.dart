import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/trip_action_outbox.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/trips/domain/upi_payment_constants.dart';

/// Answers confirm-collection with [collectionStatus] and anything else with 200; remembers each request.
class _Adapter implements HttpClientAdapter {
  _Adapter(this.collectionStatus);

  final int collectionStatus;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    final status = options.path.endsWith('/confirm-collection') ? collectionStatus : 200;
    return ResponseBody.fromString(jsonEncode({'status': status == 200}), status, headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    });
  }

  @override
  void close({bool force = false}) {}
}

DashboardRepository _repo(_Adapter adapter) {
  final dio = Dio(BaseOptions(baseUrl: 'https://gateway.example/api'))..httpClientAdapter = adapter;
  return DashboardRepository(rideDio: dio, dispatchDio: dio, earningsDio: dio, locationDio: dio, outbox: TripActionOutbox(dio));
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('the driver confirms through confirm-collection with the channel', () async {
    final adapter = _Adapter(200);
    await _repo(adapter).confirmCashPayment('r1', collectedVia: CashCollectedVia.upi);

    final request = adapter.requests.single;
    expect(request.path, endsWith('/v1/ride/rides/r1/confirm-collection'));
    expect(request.data, {'channel': 'UPI'});
    expect(request.headers['Idempotency-Key'], isNotNull);
  });

  for (final status in [403, 404]) {
    test('a $status on confirm-collection falls back to confirm-cash with collectedVia', () async {
      final adapter = _Adapter(status);
      await _repo(adapter).confirmCashPayment('r1', collectedVia: CashCollectedVia.cash);

      expect(adapter.requests, hasLength(2));
      expect(adapter.requests[1].path, endsWith('/v1/ride/rides/r1/confirm-cash'));
      expect(adapter.requests[1].data, {'collectedVia': 'CASH'});
    });
  }

  test('a refusal about the ride itself (409) is not retried on the older path', () async {
    final adapter = _Adapter(409);

    await expectLater(_repo(adapter).confirmCashPayment('r1'), throwsA(isA<DioException>()));
    expect(adapter.requests, hasLength(1));
  });
}
