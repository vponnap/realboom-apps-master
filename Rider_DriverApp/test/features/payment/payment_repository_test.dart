import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/features/payment/data/payment_repository.dart';

/// Answers every request with [body] (JSON) and [statusCode]; remembers the paths asked.
class _FakeAdapter implements HttpClientAdapter {
  _FakeAdapter(this.body, {this.statusCode = 200});

  final Object? body;
  final int statusCode;
  final List<String> paths = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    paths.add(options.path);
    return ResponseBody.fromString(jsonEncode(body), statusCode, headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    });
  }

  @override
  void close({bool force = false}) {}
}

DriverPaymentRepository _repo(_FakeAdapter adapter) {
  final dio = Dio(BaseOptions(baseUrl: 'https://gateway.example/api'))..httpClientAdapter = adapter;
  return DriverPaymentRepository(rideDio: dio, earningsDio: dio);
}

const _paidRide = {
  'id': 'r1',
  'status': 'CLOSED',
  'paymentMethod': 'Cash',
  'paymentStatus': 'COMPLETED',
  'finalFare': {'code': 'INR', 'value': 250},
};

void main() {
  group('checkPaymentByRideId', () {
    test('reads a bare RideResponse (what GET /rides/{id} returns)', () async {
      final adapter = _FakeAdapter(_paidRide);
      final tx = await _repo(adapter).checkPaymentByRideId('r1');

      expect(adapter.paths.single, '/v1/ride/rides/r1');
      expect(tx, isNotNull);
      expect(tx!.isSuccess, isTrue);
      expect(tx.transactionAmount, const Money(code: 'INR', value: 250));
      expect(tx.paymentMode, 'Cash');
    });

    test('still reads the older {object: ...} envelope', () async {
      final tx = await _repo(_FakeAdapter({'status': true, 'object': _paidRide})).checkPaymentByRideId('r1');
      expect(tx?.isSuccess, isTrue);
    });

    test('a CLOSED ride counts as paid even without paymentStatus', () async {
      final tx = await _repo(_FakeAdapter({'id': 'r1', 'status': 'CLOSED', 'estimatedFare': 90})).checkPaymentByRideId('r1');
      expect(tx?.isSuccess, isTrue);
      // A legacy bare number (old backend) is read in the default currency.
      expect(tx?.transactionAmount, const Money(code: 'INR', value: 90));
    });

    test('FAILED payment status gives a failed transaction', () async {
      final tx = await _repo(_FakeAdapter({'id': 'r1', 'status': 'PAYMENT_FAILED', 'paymentStatus': 'FAILED'}))
          .checkPaymentByRideId('r1');
      expect(tx?.isFailed, isTrue);
    });

    test('a ride still waiting for payment gives null', () async {
      final tx = await _repo(_FakeAdapter({'id': 'r1', 'status': 'PAYMENT_PENDING', 'paymentStatus': 'PENDING'}))
          .checkPaymentByRideId('r1');
      expect(tx, isNull);
    });

    test('an HTTP error gives null so the caller keeps polling', () async {
      final tx = await _repo(_FakeAdapter({'status': false}, statusCode: 503)).checkPaymentByRideId('r1');
      expect(tx, isNull);
    });
  });

  group('fetchRidePayment', () {
    test('returns method and status from a bare or enveloped ride', () async {
      final bare = await _repo(_FakeAdapter(_paidRide)).fetchRidePayment('r1');
      expect(bare?.paymentMethod, 'Cash');
      expect(bare?.isCash, isTrue);
      expect(bare?.isSettled, isTrue);

      final wrapped = await _repo(_FakeAdapter({
        'object': {'id': 'r1', 'status': 'PAYMENT_PENDING', 'paymentMethod': 'CASH'},
      })).fetchRidePayment('r1');
      expect(wrapped?.isCash, isTrue);
      expect(wrapped?.isSettled, isFalse);
    });

    test('propagates an HTTP error to the caller', () async {
      expect(_repo(_FakeAdapter({}, statusCode: 500)).fetchRidePayment('r1'), throwsA(isA<DioException>()));
    });
  });
}
