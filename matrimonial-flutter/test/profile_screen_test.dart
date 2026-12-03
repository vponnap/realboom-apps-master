import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/info_section_card.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile_enums.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/presentation/widgets/profile_completion_card.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations_en.dart';

final _l10n = AppLocalizationsEn();

MyProfile _profile({
  int completionPercentage = 40,
  List<String> photoIds = const [],
  int? heightCm,
  String? community,
  String? aboutMe,
  Diet? diet,
}) => MyProfile(
  id: 'p1',
  fullName: 'Alice',
  gender: Gender.female,
  dateOfBirth: DateTime.utc(1996, 5, 20),
  maritalStatus: MaritalStatus.neverMarried,
  photoIds: photoIds,
  reviewStatus: ReviewStatus.approved,
  referralCode: 'ABC123',
  completionPercentage: completionPercentage,
  heightCm: heightCm,
  community: community,
  aboutMe: aboutMe,
  diet: diet,
);

Widget _host(Widget child) => MaterialApp(
  theme: AppTheme.light(),
  localizationsDelegates: AppLocalizations.localizationsDelegates,
  supportedLocales: AppLocalizations.supportedLocales,
  home: Scaffold(body: SingleChildScrollView(child: child)),
);

void main() {
  group('MyProfile', () {
    /// The server computes this and the client used to drop it on the floor.
    test('parses the server-computed completion percentage', () {
      final profile = MyProfile.fromJson({
        'id': 'p1',
        'fullName': 'Alice',
        'gender': 'FEMALE',
        'dateOfBirth': '1996-05-20',
        'maritalStatus': 'NEVER_MARRIED',
        'photoIds': <String>[],
        'reviewStatus': 'APPROVED',
        'referralCode': 'ABC123',
        'completionPercentage': 74,
      });

      expect(profile.completionPercentage, 74);
    });

    test('reads annual income as {code, value} or a legacy number', () {
      Map<String, dynamic> json(Object? income) => {
        'id': 'p1',
        'fullName': 'Alice',
        'gender': 'FEMALE',
        'dateOfBirth': '1996-05-20',
        'maritalStatus': 'NEVER_MARRIED',
        'photoIds': <String>[],
        'reviewStatus': 'APPROVED',
        'referralCode': 'ABC123',
        'annualIncome': income,
      };

      expect(
        MyProfile.fromJson(
          json({'code': 'INR', 'value': 1200000}),
        ).annualIncome,
        const Money('INR', 1200000),
      );
      expect(
        MyProfile.fromJson(json(1200000)).annualIncome,
        const Money('INR', 1200000),
      );
      expect(MyProfile.fromJson(json(null)).annualIncome, isNull);
    });

    test('preference income range is sent as {code, value}', () {
      final pref = Preference.fromJson({
        'minAge': 25,
        'maxAge': 32,
        'minAnnualIncome': {'code': 'INR', 'value': 500000},
        'maxAnnualIncome': 900000,
      });

      expect(pref.input.minAnnualIncome, const Money('INR', 500000));
      expect(pref.input.maxAnnualIncome, const Money('INR', 900000));
      final out = pref.input.toJson();
      expect(out['minAnnualIncome'], {'code': 'INR', 'value': 500000});
      expect(out['maxAnnualIncome'], {'code': 'INR', 'value': 900000});
    });

    test(
      'a response without the field degrades to zero rather than throwing',
      () {
        final profile = MyProfile.fromJson({
          'id': 'p1',
          'fullName': 'Alice',
          'gender': 'FEMALE',
          'dateOfBirth': '1996-05-20',
          'maritalStatus': 'NEVER_MARRIED',
          'photoIds': <String>[],
          'reviewStatus': 'APPROVED',
          'referralCode': 'ABC123',
        });

        expect(profile.completionPercentage, 0);
      },
    );
  });

  group('InfoSectionCard', () {
    /// The bug this fixes: children was non-empty, but every InfoTile in it
    /// renders nothing for a null value, leaving a card with just a title.
    testWidgets('renders nothing when every tile is empty', (tester) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'Background',
            icon: Icons.info,
            children: [
              InfoTile(icon: Icons.group, label: 'Community'),
              InfoTile(icon: Icons.church, label: 'Religion'),
            ],
          ),
        ),
      );

      expect(find.text('Background'), findsNothing);
    });

    testWidgets('renders as soon as one tile has a value', (tester) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'Background',
            icon: Icons.info,
            children: [
              InfoTile(icon: Icons.group, label: 'Community', value: 'Reddy'),
              InfoTile(icon: Icons.church, label: 'Religion'),
            ],
          ),
        ),
      );

      expect(find.text('Background'), findsOneWidget);
      expect(find.text('Reddy'), findsOneWidget);
      expect(find.text('Religion'), findsNothing);
    });

    /// A free-form child (the About text) isn't an InfoTile and must still show.
    testWidgets('renders for a non-tile child', (tester) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'About',
            icon: Icons.info,
            children: [Text('Some words about me')],
          ),
        ),
      );

      expect(find.text('About'), findsOneWidget);
    });
  });

  group('InfoSectionCard collapsing', () {
    /// Six sections of facts at once is a wall to scroll past, not read.
    testWidgets('starts collapsed and hides the overflow behind a count', (
      tester,
    ) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'Basics',
            icon: Icons.info,
            children: [
              InfoTile(icon: Icons.cake, label: 'Age', value: '25'),
              InfoTile(icon: Icons.height, label: 'Height', value: '180cm'),
              InfoTile(icon: Icons.person, label: 'Body', value: 'Average'),
              InfoTile(icon: Icons.restaurant, label: 'Diet', value: 'Veg'),
            ],
          ),
        ),
      );

      expect(find.text('25'), findsOneWidget);
      expect(find.text('180cm'), findsOneWidget);
      expect(find.text('Average'), findsNothing);
      expect(find.text('+2'), findsOneWidget);
    });

    testWidgets('tapping the header reveals the rest', (tester) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'Basics',
            icon: Icons.info,
            children: [
              InfoTile(icon: Icons.cake, label: 'Age', value: '25'),
              InfoTile(icon: Icons.height, label: 'Height', value: '180cm'),
              InfoTile(icon: Icons.person, label: 'Body', value: 'Average'),
            ],
          ),
        ),
      );

      await tester.tap(find.text('Basics'));
      await tester.pumpAndSettle();

      expect(find.text('Average'), findsOneWidget);
      expect(find.text('+1'), findsNothing);
    });

    /// Empty facts must not be counted as hidden content — a section with two
    /// filled facts and two blanks has nothing to expand.
    testWidgets('blank facts never count towards the hidden total', (
      tester,
    ) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'Background',
            icon: Icons.info,
            children: [
              InfoTile(icon: Icons.group, label: 'Community', value: 'Reddy'),
              InfoTile(icon: Icons.church, label: 'Religion', value: 'Hindu'),
              InfoTile(icon: Icons.star, label: 'Gothram'),
              InfoTile(icon: Icons.nightlight, label: 'Nakshatra'),
            ],
          ),
        ),
      );

      expect(find.text('Reddy'), findsOneWidget);
      expect(find.text('Hindu'), findsOneWidget);
      expect(find.textContaining('+'), findsNothing);
    });

    testWidgets('collapsible: false shows everything immediately', (
      tester,
    ) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'About',
            icon: Icons.info,
            collapsible: false,
            children: [
              InfoTile(icon: Icons.cake, label: 'Age', value: '25'),
              InfoTile(icon: Icons.height, label: 'Height', value: '180cm'),
              InfoTile(icon: Icons.person, label: 'Body', value: 'Average'),
            ],
          ),
        ),
      );

      expect(find.text('Average'), findsOneWidget);
    });
  });

  group('ProfileCompletionCard', () {
    test('names what is actually missing', () {
      final missing = ProfileCompletionCard.missingFields(
        _profile(photoIds: const ['photo-1'], heightCm: 165),
        _l10n,
      );
      final labels = missing.map((field) => field.label);

      expect(labels, isNot(contains('A photo')));
      expect(labels, isNot(contains('Height')));
      expect(labels, contains('Community'));
      expect(labels, contains('Gothram'));
    });

    testWidgets('shows the server percentage, not a recomputed one', (
      tester,
    ) async {
      // A near-empty profile that the server nonetheless scored at 62 — the card
      // must report the server's number, since that is what the rest of the
      // platform uses.
      await tester.pumpWidget(
        _host(
          ProfileCompletionCard(
            profile: _profile(completionPercentage: 62),
            onComplete: () {},
          ),
        ),
      );

      expect(find.text('Profile 62% complete'), findsOneWidget);
      expect(find.text('62%'), findsOneWidget);
    });

    testWidgets('drops the nudge once nothing is missing', (tester) async {
      final complete = MyProfile(
        id: 'p1',
        fullName: 'Alice',
        gender: Gender.female,
        dateOfBirth: DateTime.utc(1996, 5, 20),
        maritalStatus: MaritalStatus.neverMarried,
        photoIds: const ['photo-1'],
        reviewStatus: ReviewStatus.approved,
        referralCode: 'ABC123',
        completionPercentage: 100,
        heightCm: 165,
        community: 'Reddy',
        religion: 'Hindu',
        motherTongue: 'Telugu',
        education: 'B.Tech',
        profession: 'Engineer',
        annualIncome: const Money('INR', 1200000),
        country: 'India',
        state: 'Telangana',
        city: 'Hyderabad',
        aboutMe: 'Hello',
        diet: Diet.vegetarian,
        gothram: 'Bharadwaja',
        nakshatra: 'Rohini',
        bodyType: BodyType.average,
        familyType: FamilyType.nuclear,
        familyValues: FamilyValues.moderate,
        createdBy: CreatedBy.self,
      );

      expect(ProfileCompletionCard.missingFields(complete, _l10n), isEmpty);

      await tester.pumpWidget(
        _host(ProfileCompletionCard(profile: complete, onComplete: () {})),
      );

      expect(find.text('Your profile is complete'), findsOneWidget);
      expect(find.text('Complete your profile'), findsNothing);
    });
  });

  _editAffordance();
}

void _editAffordance() {
  group('InfoSectionCard edit affordance', () {
    testWidgets('shows a pencil only when an editor is wired up', (
      tester,
    ) async {
      await tester.pumpWidget(
        _host(
          const InfoSectionCard(
            title: 'Basics',
            icon: Icons.info,
            children: [InfoTile(icon: Icons.cake, label: 'Age', value: '25')],
          ),
        ),
      );
      expect(find.byIcon(PhosphorIconsBold.pencilSimple), findsNothing);

      var tapped = 0;
      await tester.pumpWidget(
        _host(
          InfoSectionCard(
            title: 'Basics',
            icon: Icons.info,
            onEdit: () => tapped++,
            children: const [
              InfoTile(icon: Icons.cake, label: 'Age', value: '25'),
            ],
          ),
        ),
      );
      expect(find.byIcon(PhosphorIconsBold.pencilSimple), findsOneWidget);

      await tester.tap(find.byIcon(PhosphorIconsBold.pencilSimple));
      await tester.pumpAndSettle();
      expect(tapped, 1);
    });

    /// The pencil must not double as the expand toggle — tapping it should
    /// edit, not silently unfold the card.
    testWidgets('the pencil edits without expanding the card', (tester) async {
      await tester.pumpWidget(
        _host(
          InfoSectionCard(
            title: 'Basics',
            icon: Icons.info,
            onEdit: () {},
            children: const [
              InfoTile(icon: Icons.cake, label: 'Age', value: '25'),
              InfoTile(icon: Icons.height, label: 'Height', value: '180cm'),
              InfoTile(icon: Icons.person, label: 'Body', value: 'Average'),
            ],
          ),
        ),
      );

      await tester.tap(find.byIcon(PhosphorIconsBold.pencilSimple));
      await tester.pumpAndSettle();

      expect(find.text('Average'), findsNothing);
    });
  });
}
