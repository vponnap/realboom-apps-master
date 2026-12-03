import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/doc_upload/doc_upload_field.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/doc_upload/doc_upload_rules.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/doc_upload/document_opener.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/doc_upload/document_picker.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/doc_upload/document_preview_screen.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/doc_upload/picked_document.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

/// A real 1x1 PNG, so the image widgets can decode it.
final Uint8List _png = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==',
);

PickedDocument _pdf({int size = 2048}) =>
    PickedDocument(name: 'aadhaar.pdf', bytes: Uint8List(size)..[0] = 1);

PickedDocument _photo() => PickedDocument(name: 'selfie.png', bytes: _png);

class _FakePicker implements DocumentPicker {
  PickedDocument? next;
  Object? error;
  final List<DocumentSource> asked = [];

  @override
  Future<PickedDocument?> pick(
    DocumentSource source,
    DocUploadRules rules,
  ) async {
    asked.add(source);
    if (error != null) throw error!;
    return next;
  }
}

class _FakeOpener implements DocumentOpener {
  OpenOutcome outcome = OpenOutcome.opened;
  final List<PickedDocument> opened = [];

  @override
  Future<OpenOutcome> open(PickedDocument document) async {
    opened.add(document);
    return outcome;
  }
}

class _Host extends StatefulWidget {
  const _Host({
    required this.picker,
    required this.opener,
    this.initial,
    this.rules = DocUploadRules.standard,
    this.sources = const [
      DocumentSource.camera,
      DocumentSource.gallery,
      DocumentSource.files,
    ],
    this.removable = true,
    this.enabled = true,
    this.required = false,
    this.errorText,
    this.onRejected,
  });

  final _FakePicker picker;
  final _FakeOpener opener;
  final PickedDocument? initial;
  final DocUploadRules rules;
  final List<DocumentSource> sources;
  final bool removable;
  final bool enabled;
  final bool required;
  final String? errorText;
  final ValueChanged<DocumentRejection>? onRejected;

  @override
  State<_Host> createState() => _HostState();
}

class _HostState extends State<_Host> {
  PickedDocument? value;
  final List<PickedDocument?> changes = [];

  @override
  void initState() {
    super.initState();
    value = widget.initial;
  }

  @override
  Widget build(BuildContext context) {
    return ProviderScope(
      overrides: [
        documentPickerProvider.overrideWithValue(widget.picker),
        documentOpenerProvider.overrideWithValue(widget.opener),
      ],
      child: MaterialApp(
        theme: AppTheme.light(),
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(
          body: SingleChildScrollView(
            padding: const EdgeInsets.all(16),
            child: DocUploadField(
              label: 'Aadhaar card',
              value: value,
              rules: widget.rules,
              sources: widget.sources,
              removable: widget.removable,
              enabled: widget.enabled,
              required: widget.required,
              errorText: widget.errorText,
              onRejected: widget.onRejected,
              onChanged: (v) => setState(() {
                changes.add(v);
                value = v;
              }),
            ),
          ),
        ),
      ),
    );
  }
}

_HostState _state(WidgetTester tester) =>
    tester.state<_HostState>(find.byType(_Host));

void main() {
  group('PickedDocument', () {
    test('knows what kind of file it is', () {
      expect(
        PickedDocument(name: 'a.JPG', bytes: Uint8List(1)).kind,
        DocumentKind.image,
      );
      expect(
        PickedDocument(name: 'a.heic', bytes: Uint8List(1)).isImage,
        isTrue,
      );
      expect(
        PickedDocument(name: 'a.pdf', bytes: Uint8List(1)).kind,
        DocumentKind.pdf,
      );
      expect(
        PickedDocument(name: 'a.docx', bytes: Uint8List(1)).kind,
        DocumentKind.word,
      );
      expect(
        PickedDocument(name: 'a.xlsx', bytes: Uint8List(1)).kind,
        DocumentKind.spreadsheet,
      );
      expect(
        PickedDocument(name: 'a.txt', bytes: Uint8List(1)).kind,
        DocumentKind.text,
      );
      expect(
        PickedDocument(name: 'a.bin', bytes: Uint8List(1)).kind,
        DocumentKind.other,
      );
    });

    test('a given media type wins over the extension', () {
      final doc = PickedDocument(
        name: 'scan',
        bytes: Uint8List(1),
        mimeType: 'application/pdf',
      );
      expect(doc.kind, DocumentKind.pdf);
      expect(doc.mimeType, 'application/pdf');
    });

    test('the media type comes from the extension otherwise', () {
      expect(
        PickedDocument(name: 'a.png', bytes: Uint8List(1)).mimeType,
        'image/png',
      );
      expect(
        PickedDocument(name: 'a.xyz', bytes: Uint8List(1)).mimeType,
        'application/octet-stream',
      );
      expect(
        PickedDocument(
          name: 'a.png',
          bytes: Uint8List(1),
          mimeType: '  ',
        ).mimeType,
        'image/png',
      );
    });

    test('extension and safe file name', () {
      expect(extensionOf('photo.final.JPEG'), 'jpeg');
      expect(extensionOf('noext'), '');
      expect(extensionOf('trailing.'), '');
      expect(
        PickedDocument(name: r'a/b\c:d?.pdf', bytes: Uint8List(1)).safeFileName,
        'a_b_c_d_.pdf',
      );
      expect(
        PickedDocument(name: '   ', bytes: Uint8List(1)).safeFileName,
        'document',
      );
    });

    test('sizes read as people say them', () {
      expect(formatDocumentSize(850), '850 B');
      expect(formatDocumentSize(12.4 * 1024 ~/ 1), '12.4 KB');
      expect(formatDocumentSize(3 * 1024 * 1024 + 200 * 1024), '3.2 MB');
    });
  });

  group('DocUploadRules', () {
    test('accepts a fitting file', () {
      expect(DocUploadRules.standard.check(_pdf()), isNull);
      expect(DocUploadRules.standard.check(_photo()), isNull);
    });

    test('refuses an empty file, a wrong type and a big file', () {
      expect(
        DocUploadRules.standard.check(
          PickedDocument(name: 'a.pdf', bytes: Uint8List(0)),
        ),
        DocumentRejection.empty,
      );
      expect(
        DocUploadRules.standard.check(
          PickedDocument(name: 'a.zip', bytes: Uint8List(10)),
        ),
        DocumentRejection.unsupportedType,
      );
      expect(
        const DocUploadRules(maxSizeMb: 1).check(_pdf(size: 1024 * 1024 + 1)),
        DocumentRejection.tooLarge,
      );
      expect(
        const DocUploadRules(maxSizeMb: 1).check(_pdf(size: 1024 * 1024)),
        isNull,
      );
    });

    test('photos-only refuses a PDF', () {
      expect(
        DocUploadRules.imagesOnly.check(_pdf()),
        DocumentRejection.unsupportedType,
      );
      expect(DocUploadRules.imagesOnly.check(_photo()), isNull);
      expect(DocUploadRules.imagesOnly.allowsImages, isTrue);
    });

    test('the chooser extensions and the hint follow the allowed kinds', () {
      expect(
        DocUploadRules.standard.allowedExtensions,
        containsAll(['pdf', 'doc', 'docx', 'jpg', 'png']),
      );
      expect(DocUploadRules.standard.allowedExtensions, isNot(contains('xls')));
      expect(DocUploadRules.standard.typesLabel, 'PDF, JPG, PNG, DOC');
      expect(DocUploadRules.imagesOnly.typesLabel, 'JPG, PNG');
      expect(DocUploadRules.standard.maxSizeMb, kDocumentMaxSizeMb);
      expect(
        const DocUploadRules(
          allowedKinds: {DocumentKind.spreadsheet, DocumentKind.text},
        ).allowedExtensions,
        ['xls', 'xlsx', 'txt'],
      );
    });
  });

  group('DocUploadField', () {
    testWidgets('an empty field invites a file and says what it takes', (
      tester,
    ) async {
      await tester.pumpWidget(
        _Host(picker: _FakePicker(), opener: _FakeOpener(), required: true),
      );

      // The red asterisk is a span of the same label.
      expect(find.text('Aadhaar card *', findRichText: true), findsOneWidget);
      expect(find.text('Tap to add a file'), findsOneWidget);
      expect(find.text('PDF, JPG, PNG, DOC up to 10 MB'), findsOneWidget);
    });

    testWidgets(
      'offers the camera, gallery and files, then returns the chosen file',
      (tester) async {
        final picker = _FakePicker()..next = _pdf();
        await tester.pumpWidget(_Host(picker: picker, opener: _FakeOpener()));

        await tester.tap(find.text('Tap to add a file'));
        await tester.pumpAndSettle();
        expect(find.text('Take a photo'), findsOneWidget);
        expect(find.text('Choose from gallery'), findsOneWidget);
        expect(find.text('Choose a file'), findsOneWidget);

        await tester.tap(find.text('Choose a file'));
        await tester.pumpAndSettle();

        expect(picker.asked, [DocumentSource.files]);
        expect(_state(tester).changes, hasLength(1));
        expect(find.text('aadhaar.pdf'), findsOneWidget);
        expect(find.text('2.0 KB · PDF'), findsOneWidget);
      },
    );

    testWidgets('a single source goes straight to the chooser', (tester) async {
      final picker = _FakePicker()..next = _photo();
      await tester.pumpWidget(
        _Host(
          picker: picker,
          opener: _FakeOpener(),
          sources: const [DocumentSource.camera],
        ),
      );

      await tester.tap(find.text('Tap to add a file'));
      await tester.pumpAndSettle();

      expect(find.text('Take a photo'), findsNothing);
      expect(picker.asked, [DocumentSource.camera]);
      expect(find.text('selfie.png'), findsOneWidget);
    });

    testWidgets('backing out of the chooser changes nothing', (tester) async {
      final picker = _FakePicker();
      await tester.pumpWidget(_Host(picker: picker, opener: _FakeOpener()));

      await tester.tap(find.text('Tap to add a file'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Choose a file'));
      await tester.pumpAndSettle();

      expect(_state(tester).changes, isEmpty);
      expect(find.text('Tap to add a file'), findsOneWidget);
    });

    testWidgets('turns away a file that is too big and says so', (
      tester,
    ) async {
      final picker = _FakePicker()..next = _pdf(size: 11 * 1024 * 1024);
      DocumentRejection? rejected;
      await tester.pumpWidget(
        _Host(
          picker: picker,
          opener: _FakeOpener(),
          onRejected: (r) => rejected = r,
        ),
      );

      await tester.tap(find.text('Tap to add a file'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Choose a file'));
      await tester.pumpAndSettle();

      expect(rejected, DocumentRejection.tooLarge);
      expect(find.text('That file is larger than 10 MB.'), findsOneWidget);
      expect(_state(tester).changes, isEmpty);
    });

    testWidgets('turns away a file of the wrong type', (tester) async {
      final picker = _FakePicker()
        ..next = PickedDocument(name: 'x.zip', bytes: Uint8List(10));
      await tester.pumpWidget(
        _Host(
          picker: picker,
          opener: _FakeOpener(),
          rules: DocUploadRules.imagesOnly,
        ),
      );

      await tester.tap(find.text('Tap to add a file'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Choose from gallery'));
      await tester.pumpAndSettle();

      expect(
        find.text("That file type isn't accepted. Use JPG, PNG."),
        findsOneWidget,
      );
      expect(_state(tester).changes, isEmpty);
    });

    testWidgets('a failing chooser is reported, not thrown', (tester) async {
      final picker = _FakePicker()..error = StateError('permission denied');
      await tester.pumpWidget(_Host(picker: picker, opener: _FakeOpener()));

      await tester.tap(find.text('Tap to add a file'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Take a photo'));
      await tester.pumpAndSettle();

      expect(find.text('Could not read that file. Try again.'), findsOneWidget);
      expect(find.text('Tap to add a file'), findsOneWidget);
    });

    testWidgets('View hands a PDF to the device\'s own app', (tester) async {
      final opener = _FakeOpener();
      final pdf = _pdf();
      await tester.pumpWidget(
        _Host(picker: _FakePicker(), opener: opener, initial: pdf),
      );

      await tester.tap(find.text('View'));
      await tester.pumpAndSettle();

      expect(opener.opened, [pdf]);
      expect(find.byType(DocumentPreviewScreen), findsNothing);
    });

    testWidgets('says when nothing on the device can open the file', (
      tester,
    ) async {
      final opener = _FakeOpener()..outcome = OpenOutcome.noApp;
      await tester.pumpWidget(
        _Host(picker: _FakePicker(), opener: opener, initial: _pdf()),
      );

      await tester.tap(find.text('View'));
      await tester.pumpAndSettle();
      expect(
        find.text('No app on this device can open this file.'),
        findsOneWidget,
      );

      opener.outcome = OpenOutcome.failed;
      await tester.tap(find.text('View'));
      await tester.pumpAndSettle();
      expect(find.text('Could not open the file.'), findsOneWidget);
    });

    testWidgets('View shows a photo full screen, not in another app', (
      tester,
    ) async {
      final opener = _FakeOpener();
      await tester.pumpWidget(
        _Host(picker: _FakePicker(), opener: opener, initial: _photo()),
      );

      await tester.tap(find.text('View'));
      await tester.pumpAndSettle();

      expect(find.byType(DocumentPreviewScreen), findsOneWidget);
      expect(find.text('selfie.png'), findsWidgets);
      expect(opener.opened, isEmpty);
    });

    testWidgets('tapping the thumbnail opens the photo too', (tester) async {
      await tester.pumpWidget(
        _Host(picker: _FakePicker(), opener: _FakeOpener(), initial: _photo()),
      );

      await tester.tap(find.byType(Image).first);
      await tester.pumpAndSettle();

      expect(find.byType(DocumentPreviewScreen), findsOneWidget);
    });

    testWidgets('Replace chooses another file; Remove clears it', (
      tester,
    ) async {
      final picker = _FakePicker()..next = _photo();
      await tester.pumpWidget(
        _Host(picker: picker, opener: _FakeOpener(), initial: _pdf()),
      );

      await tester.tap(find.text('Replace'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Choose from gallery'));
      await tester.pumpAndSettle();
      expect(find.text('selfie.png'), findsOneWidget);
      expect(find.text('aadhaar.pdf'), findsNothing);

      await tester.tap(find.text('Remove'));
      await tester.pumpAndSettle();
      expect(_state(tester).changes.last, isNull);
      expect(find.text('Tap to add a file'), findsOneWidget);
    });

    testWidgets('a document that must stay has no Remove', (tester) async {
      await tester.pumpWidget(
        _Host(
          picker: _FakePicker(),
          opener: _FakeOpener(),
          initial: _pdf(),
          removable: false,
        ),
      );
      expect(find.text('Remove'), findsNothing);
      expect(find.text('Replace'), findsOneWidget);
    });

    testWidgets('a disabled field can still be viewed but not changed', (
      tester,
    ) async {
      await tester.pumpWidget(
        _Host(
          picker: _FakePicker(),
          opener: _FakeOpener(),
          initial: _pdf(),
          enabled: false,
        ),
      );
      expect(find.text('View'), findsOneWidget);
      expect(find.text('Replace'), findsNothing);
      expect(find.text('Remove'), findsNothing);
    });

    testWidgets('a disabled empty field does nothing when tapped', (
      tester,
    ) async {
      final picker = _FakePicker()..next = _pdf();
      await tester.pumpWidget(
        _Host(picker: picker, opener: _FakeOpener(), enabled: false),
      );

      await tester.tap(find.text('Tap to add a file'));
      await tester.pumpAndSettle();

      expect(picker.asked, isEmpty);
    });

    testWidgets('shows an error the screen supplies', (tester) async {
      await tester.pumpWidget(
        _Host(
          picker: _FakePicker(),
          opener: _FakeOpener(),
          errorText: 'This document is required',
        ),
      );
      expect(find.text('This document is required'), findsOneWidget);
    });
  });

  group('DocumentPreviewScreen', () {
    Future<TransformationController> open(WidgetTester tester) async {
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: DocumentPreviewScreen(document: _photo()),
        ),
      );
      await tester.pumpAndSettle();
      return tester
          .widget<InteractiveViewer>(find.byType(InteractiveViewer))
          .transformationController!;
    }

    testWidgets('fits the whole photo and shows its name', (tester) async {
      final controller = await open(tester);
      final image = tester.widget<Image>(find.byType(Image));

      expect(image.fit, BoxFit.contain);
      expect(find.text('selfie.png'), findsOneWidget);
      expect(controller.value.getMaxScaleOnAxis(), 1);
    });

    testWidgets(
      'double-tap zooms in, and double-tap again returns to the full photo',
      (tester) async {
        final controller = await open(tester);
        final target = tester.getCenter(find.byType(InteractiveViewer));

        await tester.tapAt(target);
        await tester.pump(kDoubleTapMinTime);
        await tester.tapAt(target);
        await tester.pumpAndSettle();
        expect(
          controller.value.getMaxScaleOnAxis(),
          closeTo(DocumentPreviewScreen.doubleTapScale, 0.01),
        );

        await tester.tapAt(target);
        await tester.pump(kDoubleTapMinTime);
        await tester.tapAt(target);
        await tester.pumpAndSettle();
        expect(controller.value.getMaxScaleOnAxis(), 1);
      },
    );

    testWidgets('a photo that cannot be drawn offers to open it elsewhere', (
      tester,
    ) async {
      final opener = _FakeOpener();
      await tester.pumpWidget(
        ProviderScope(
          overrides: [documentOpenerProvider.overrideWithValue(opener)],
          child: MaterialApp(
            theme: AppTheme.light(),
            localizationsDelegates: AppLocalizations.localizationsDelegates,
            supportedLocales: AppLocalizations.supportedLocales,
            home: DocumentPreviewScreen(
              document: PickedDocument(
                name: 'broken.heic',
                bytes: Uint8List.fromList([1, 2, 3]),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('This photo cannot be shown here.'), findsOneWidget);
      await tester.tap(find.text('View'));
      // The screen listens for a double-tap, so a plain tap on the button lands a moment later.
      await tester.pump(kDoubleTapTimeout + const Duration(milliseconds: 50));
      expect(opener.opened, hasLength(1));
    });
  });
}
