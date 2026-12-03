import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/network/api_client.dart';
import 'driver_models.dart';

final driverRepositoryProvider = Provider(
  (ref) => DriverRepository(ref.read(apiClientProvider).dio),
);

class DriverRepository {
  DriverRepository(this.dio);
  final Dio dio;
  dynamic _data(Response<Map<String, dynamic>> r) => r.data!['data'];
  Future<Map<String, dynamic>> profile() async => Map<String, dynamic>.from(
    _data(await dio.get<Map<String, dynamic>>('/api/v1/driver/profile')) as Map,
  );
  Future<Map<String, dynamic>> status(String availability) async =>
      Map<String, dynamic>.from(
        _data(
              await dio.put<Map<String, dynamic>>(
                '/api/v1/driver/status',
                data: {'availability': availability},
              ),
            )
            as Map,
      );
  Future<List<DeliveryAssignment>> available() async =>
      ((_data(
                    await dio.get<Map<String, dynamic>>(
                      '/api/v1/driver/deliveries/available',
                    ),
                  )
                  as List?) ??
              [])
          .map(
            (e) => DeliveryAssignment.fromJson(
              Map<String, dynamic>.from(e as Map),
            ),
          )
          .toList();
  Future<DeliveryAssignment?> current() async {
    final value = _data(
      await dio.get<Map<String, dynamic>>('/api/v1/driver/deliveries/current'),
    );
    return value == null
        ? null
        : DeliveryAssignment.fromJson(Map<String, dynamic>.from(value as Map));
  }

  Future<DeliveryAssignment> action(
    String id,
    String action, {
    Map<String, dynamic>? body,
  }) async => DeliveryAssignment.fromJson(
    Map<String, dynamic>.from(
      _data(
            await dio.post<Map<String, dynamic>>(
              '/api/v1/driver/deliveries/$id/$action',
              data: body ?? const {},
            ),
          )
          as Map,
    ),
  );
  Future<void> location(double lat, double lng, double heading, double speed) =>
      dio.post(
        '/api/v1/driver/location',
        data: {
          'latitude': lat,
          'longitude': lng,
          'heading': heading,
          'speed': speed,
          'timestamp': DateTime.now().toUtc().toIso8601String(),
        },
      );
  Future<List<Map<String, dynamic>>> history() async =>
      ((_data(
                    await dio.get<Map<String, dynamic>>(
                      '/api/v1/driver/deliveries/history',
                    ),
                  )
                  as List?) ??
              [])
          .map((e) => Map<String, dynamic>.from(e as Map))
          .toList();
  Future<Map<String, dynamic>> earnings() async => Map<String, dynamic>.from(
    _data(await dio.get<Map<String, dynamic>>('/api/v1/driver/earnings'))
        as Map,
  );
}
