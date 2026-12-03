import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/platform_config/data/platform_config_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/platform_config/domain/platform_config_option.dart';

import 'support/fake_http.dart';

void main() {
  test('reads the public reference list, which needs no sign-in', () async {
    final adapter = FakeAdapter(
      (request) => (
        200,
        {
          'content': [
            {
              'id': 'o1',
              'category': 'COMMUNITY',
              'value': 'Brahmin',
              'parentValue': null,
              'active': true,
              'displayOrder': 1,
            },
          ],
          'number': 0,
          'size': 200,
          'totalElements': 1,
          'totalPages': 1,
          'last': true,
          'first': true,
        },
      ),
    );
    final repository = PlatformConfigRepository(
      Dio()..httpClientAdapter = adapter,
    );

    final page = await repository.getOptions(PlatformConfigCategory.community);

    final request = adapter.requests.single;
    expect(request.path, '/config/public-options');
    expect(request.path, isNot('/config/options'));
    expect(page.items.single.value, 'Brahmin');
  });

  test('asks for the category in the wire spelling', () async {
    final adapter = FakeAdapter(
      (request) => (
        200,
        {
          'content': [],
          'number': 0,
          'size': 200,
          'totalElements': 0,
          'totalPages': 0,
          'last': true,
          'first': true,
        },
      ),
    );
    final repository = PlatformConfigRepository(
      Dio()..httpClientAdapter = adapter,
    );

    await repository.getOptions(PlatformConfigCategory.motherTongue);

    expect(adapter.requests.single.path, '/config/public-options');
  });
}
