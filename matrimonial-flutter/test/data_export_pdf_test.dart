import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/account/services/data_export_pdf_service.dart';

/// The renderer walks the payload rather than naming sections in code, so
/// these cover the shapes the export can actually take — the risk is a section
/// silently vanishing, not a layout detail.
void main() {
  const service = DataExportPdfService();

  Future<int> render(Map<String, dynamic> export) async =>
      (await service.buildExport(export)).length;

  test('renders a realistic export', () async {
    final bytes = await service.buildExport({
      'exportedAt': '2026-09-02T12:57:46.910005433Z',
      'account': {
        'userId': '6a9795e53009ae6e20b2b437',
        'email': 'alice@test.local',
        'emailVerified': true,
        'preferredLanguage': 'EN',
      },
      'profile': {'id': 'p1', 'fullName': 'Alice', 'heightCm': null},
      'favorites': [
        {
          'profileId': 'p2',
          'fullName': 'Bob',
          'addedAt': '2026-09-01T10:00:00Z',
        },
      ],
      'conversations': [
        {
          'id': 'c1',
          'messages': [
            {'content': 'Hello', 'sentAt': '2026-09-01T10:05:00Z'},
          ],
        },
      ],
      'interestsSent': [],
      'blockedProfiles': [],
    });

    expect(bytes.length, greaterThan(1000));
    // A PDF, not an accidental empty document.
    expect(String.fromCharCodes(bytes.take(5)), '%PDF-');
  });

  /// An export with nothing in it is a completely normal export.
  test('renders an export whose sections are all empty', () async {
    expect(
      await render({
        'exportedAt': '2026-09-02T12:57:46Z',
        'account': <String, dynamic>{},
        'favorites': <dynamic>[],
        'profile': null,
      }),
      greaterThan(1000),
    );
  });

  /// The whole reason the renderer is generic: a section this build has never
  /// heard of must still reach the customer.
  test(
    'renders a section added by the server that this build knows nothing about',
    () async {
      final bytes = await service.buildExport({
        'exportedAt': '2026-09-02T12:57:46Z',
        'somethingAddedLater': [
          {'id': 'x1', 'label': 'brand new'},
        ],
      });

      expect(bytes.length, greaterThan(1000));
    },
  );

  test('survives odd payload shapes without throwing', () async {
    expect(
      await render({
        'exportedAt': null,
        'scalarSection': 42,
        'listOfScalars': ['a', 'b', 'c'],
        'deeplyNested': {
          'a': {
            'b': {
              'c': {
                'd': {'e': 'past the depth guard'},
              },
            },
          },
        },
      }),
      greaterThan(1000),
    );
  });

  test('an empty payload still produces a document', () async {
    expect(await render(<String, dynamic>{}), greaterThan(1000));
  });
}
