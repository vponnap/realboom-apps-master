import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/features/onboarding/data/drive_location_models.dart';
import 'package:rider_driverapp/features/onboarding/data/onboarding_repository.dart';
import 'package:rider_driverapp/features/onboarding/data/signup_organization_repository.dart';

import '../../support/fake_http.dart';

const _submission = {'id': 's1', 'typeCode': 'DRIVER', 'status': 'IN_PROGRESS', 'answers': <String, Object>{}};

Map<String, dynamic> _sentBody(FakeHttpAdapter adapter) {
  final data = adapter.requests.single.data;
  return Map<String, dynamic>.from(data is String ? jsonDecode(data) as Map : data as Map);
}

void main() {
  group('createSubmission', () {
    test('sends the organization code and franchise id with the user id', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {'status': true, 'data': _submission}));
      final repo = OnboardingRepository(dio: fakeDio(adapter));

      final result = await repo.createSubmission(type: 'DRIVER', organizationCode: 'ACME', franchiseId: 'f-1');

      expect(result.id, 's1');
      expect(adapter.requests.single.method, 'POST');
      expect(adapter.requests.single.path, '/DRIVER/submissions');
      expect(_sentBody(adapter), {'userId': null, 'organizationCode': 'ACME', 'franchiseId': 'f-1'});
    });

    test('leaves out an organization and franchise that were not chosen (company-run)', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {'status': true, 'data': _submission}));
      final repo = OnboardingRepository(dio: fakeDio(adapter));

      await repo.createSubmission(type: 'DRIVER', organizationCode: '', franchiseId: null);

      expect(_sentBody(adapter), {'userId': null});
    });

    test('a 400 answer surfaces the server message', () async {
      final adapter = FakeHttpAdapter(
          (_) async => (400, {'status': false, 'message': 'organizationCode is required: choose one'}));
      final repo = OnboardingRepository(dio: fakeDio(adapter));

      expect(
        () => repo.createSubmission(type: 'DRIVER'),
        throwsA(predicate((e) => e.toString().contains('organizationCode is required'))),
      );
    });
  });

  group('getActiveSchema', () {
    const schemaAnswer = {
      'status': true,
      'data': {'id': 'sc', 'typeCode': 'DRIVER', 'version': 1, 'status': 'PUBLISHED', 'definition': {'steps': []}},
    };

    test('sends the organization code and city when given', () async {
      final adapter = FakeHttpAdapter((_) async => (200, schemaAnswer));
      await OnboardingRepository(dio: fakeDio(adapter))
          .getActiveSchema('DRIVER', organizationCode: 'ACME', city: 'Bengaluru');

      expect(adapter.requests.single.path, '/DRIVER/active-schema');
      expect(adapter.requests.single.queryParameters, {'organizationCode': 'ACME', 'city': 'Bengaluru'});
    });

    test('sends no query parameters for a resumed form', () async {
      final adapter = FakeHttpAdapter((_) async => (200, schemaAnswer));
      await OnboardingRepository(dio: fakeDio(adapter)).getActiveSchema('DRIVER');

      expect(adapter.requests.single.queryParameters, isEmpty);
    });
  });

  group('getFranchiseOptions', () {
    test('asks for the organization and parses the options, dropping ones without an id', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {
            'status': true,
            'data': [
              {'franchiseId': 'f-1', 'code': 'BLR-N', 'name': 'Bangalore North', 'cityId': 'c-blr', 'cityName': 'Bengaluru'},
              {'franchiseId': '', 'code': 'X', 'name': 'Broken', 'cityId': 'c-x', 'cityName': 'X'},
              {'franchiseId': 'f-2', 'code': 'HYD', 'name': '', 'cityId': 'c-hyd', 'cityName': ''},
            ],
          }));
      final repo = OnboardingRepository(dio: fakeDio(adapter));

      final options = await repo.getFranchiseOptions(type: 'DRIVER', organizationCode: 'ACME');

      final request = adapter.requests.single;
      expect(request.method, 'GET');
      expect(request.path, '/DRIVER/franchise-options');
      expect(request.queryParameters, {'organizationCode': 'ACME'});
      expect(options.map((o) => o.franchiseId), ['f-1', 'f-2']);
      expect(options.first.cityName, 'Bengaluru');
      // Missing names fall back to the code / city id.
      expect(options.last.name, 'HYD');
      expect(options.last.cityName, 'c-hyd');
    });

    test('no organization: no query parameter; a non-list answer is an empty list', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {'status': true, 'data': null}));
      final repo = OnboardingRepository(dio: fakeDio(adapter));

      final options = await repo.getFranchiseOptions(type: 'DRIVER');

      expect(adapter.requests.single.queryParameters, isEmpty);
      expect(options, isEmpty);
    });

    test('status false carries the message as the error', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {'status': false, 'message': 'Unknown organization'}));
      final repo = OnboardingRepository(dio: fakeDio(adapter));

      expect(
        () => repo.getFranchiseOptions(type: 'DRIVER', organizationCode: 'NOPE'),
        throwsA(predicate((e) => e.toString().contains('Unknown organization'))),
      );
    });

    test('HTTP 400 carries the message as the error', () async {
      final adapter = FakeHttpAdapter((_) async => (400, {'status': false, 'message': 'Organization not open'}));
      final repo = OnboardingRepository(dio: fakeDio(adapter));

      expect(
        () => repo.getFranchiseOptions(type: 'DRIVER', organizationCode: 'X'),
        throwsA(predicate((e) => e.toString().contains('Organization not open'))),
      );
    });
  });

  group('SignupOrganizationRepository', () {
    test('lists the organizations of the driver application from responseObject', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {
            'success': true,
            'responseObject': [
              {'code': 'ACME', 'name': 'Acme Rides'},
              {'code': '', 'name': 'No code'},
              {'code': 'BETA', 'name': ''},
            ],
          }));
      final repo = SignupOrganizationRepository(dio: fakeDio(adapter));

      final orgs = await repo.list();

      expect(adapter.requests.single.path, '/identity/auth/signup-organizations');
      expect(adapter.requests.single.queryParameters, {'applicationCode': 'BESTRIDE_RIDER_APP'});
      expect(orgs, const [SignupOrganization(code: 'ACME', name: 'Acme Rides'), SignupOrganization(code: 'BETA', name: 'BETA')]);
    });

    test('no list in the answer is an empty list', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {'success': true}));
      expect(await SignupOrganizationRepository(dio: fakeDio(adapter)).list(), isEmpty);
    });

    test('a failed call throws with the server message', () async {
      final adapter = FakeHttpAdapter((_) async => (503, {'message': 'UAM is down'}));
      expect(
        () => SignupOrganizationRepository(dio: fakeDio(adapter)).list(),
        throwsA(predicate((e) => e.toString().contains('UAM is down'))),
      );
    });
  });

  test('FranchiseCity.group groups by city, sorted by city then franchise name', () {
    const options = [
      FranchiseOption(franchiseId: 'f3', code: 'c3', name: 'zeta', cityId: 'blr', cityName: 'Bengaluru'),
      FranchiseOption(franchiseId: 'f1', code: 'c1', name: 'Hyd One', cityId: 'hyd', cityName: 'Hyderabad'),
      FranchiseOption(franchiseId: 'f2', code: 'c2', name: 'Alpha', cityId: 'blr', cityName: 'Bengaluru'),
      FranchiseOption(franchiseId: 'f4', code: 'c4', name: 'Agra', cityId: 'agr', cityName: 'agra'),
    ];

    final cities = FranchiseCity.group(options);

    expect(cities.map((c) => c.cityName), ['agra', 'Bengaluru', 'Hyderabad']);
    expect(cities[1].franchises.map((f) => f.franchiseId), ['f2', 'f3']);
  });
}
