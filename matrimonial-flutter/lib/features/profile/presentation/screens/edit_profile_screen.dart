import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/money/money.dart';
import '../../../../core/money/money_constants.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/field_info_button.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/util/validators.dart';
import '../../../../core/widgets/app_choice_chips.dart';
import '../../../../core/widgets/app_scaffold.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../engagement/providers/engagement_providers.dart';
import '../../../platform_config/domain/platform_config_option.dart';
import '../../domain/profile.dart';
import '../../domain/profile_enums.dart';
import '../../providers/my_profile_provider.dart';
import '../widgets/platform_config_text_field.dart';

/// One form for both create (no existing profile yet) and edit (full
/// replace) — matrimonial-api's `PUT /api/profiles/me` clears any field
/// omitted from the payload, so this always submits every field.
class EditProfileScreen extends ConsumerStatefulWidget {
  const EditProfileScreen({super.key, this.existing, this.initialStep = 0});

  final MyProfile? existing;

  /// Which step to open on. The profile screen's per-section pencils pass the
  /// matching index so editing one fact doesn't mean paging through the rest.
  final int initialStep;

  @override
  ConsumerState<EditProfileScreen> createState() => _EditProfileScreenState();
}

class _EditProfileScreenState extends ConsumerState<EditProfileScreen> {
  late final _fullName = TextEditingController(text: widget.existing?.fullName);
  late final _height = TextEditingController(
    text: widget.existing?.heightCm?.toString(),
  );
  late final _community = TextEditingController(
    text: widget.existing?.community,
  );
  late final _religion = TextEditingController(text: widget.existing?.religion);
  late final _motherTongue = TextEditingController(
    text: widget.existing?.motherTongue,
  );
  late final _education = TextEditingController(
    text: widget.existing?.education,
  );
  late final _profession = TextEditingController(
    text: widget.existing?.profession,
  );
  late final _annualIncome = TextEditingController(
    text: widget.existing?.annualIncome?.value.round().toString(),
  );
  late final _country = TextEditingController(text: widget.existing?.country);
  late final _state = TextEditingController(text: widget.existing?.state);
  late final _city = TextEditingController(text: widget.existing?.city);
  late final _aboutMe = TextEditingController(text: widget.existing?.aboutMe);
  late final _gothram = TextEditingController(text: widget.existing?.gothram);
  late final _nakshatra = TextEditingController(
    text: widget.existing?.nakshatra,
  );

  late Gender _gender = widget.existing?.gender ?? Gender.female;
  late DateTime? _dateOfBirth = widget.existing?.dateOfBirth;
  late MaritalStatus _maritalStatus =
      widget.existing?.maritalStatus ?? MaritalStatus.neverMarried;
  Diet? _diet;
  BodyType? _bodyType;
  FamilyType? _familyType;
  FamilyValues? _familyValues;
  CreatedBy? _createdBy;

  @override
  void initState() {
    super.initState();
    _diet = widget.existing?.diet;
    _bodyType = widget.existing?.bodyType;
    _familyType = widget.existing?.familyType;
    _familyValues = widget.existing?.familyValues;
    _createdBy = widget.existing?.createdBy;
  }

  @override
  void dispose() {
    _pageController.dispose();
    for (final c in [
      _fullName,
      _height,
      _community,
      _religion,
      _motherTongue,
      _education,
      _profession,
      _annualIncome,
      _country,
      _state,
      _city,
      _aboutMe,
      _gothram,
      _nakshatra,
    ]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _pickDateOfBirth() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: _dateOfBirth ?? DateTime(now.year - 25),
      firstDate: DateTime(now.year - 100),
      lastDate: DateTime(now.year - 18, now.month, now.day),
    );
    if (picked != null) setState(() => _dateOfBirth = picked);
  }

  Future<void> _submit() async {
    // Every page, not just the last: a customer can jump straight to step 4
    // from the profile, so the earlier ones may never have been touched.
    for (final key in _formKeys) {
      if (!(key.currentState?.validate() ?? true)) return;
    }
    if (_dateOfBirth == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(AppLocalizations.of(context).editProfileDobRequired),
        ),
      );
      return;
    }
    int? parseIntOrNull(String text) =>
        text.trim().isEmpty ? null : int.tryParse(text.trim());
    String? textOrNull(String text) => text.trim().isEmpty ? null : text.trim();

    final input = ProfileInput(
      fullName: _fullName.text.trim(),
      gender: _gender,
      dateOfBirth: _dateOfBirth!,
      maritalStatus: _maritalStatus,
      heightCm: parseIntOrNull(_height.text),
      community: textOrNull(_community.text),
      religion: textOrNull(_religion.text),
      motherTongue: textOrNull(_motherTongue.text),
      education: textOrNull(_education.text),
      profession: textOrNull(_profession.text),
      annualIncome: Money.fromJson(
        parseIntOrNull(_annualIncome.text),
        defaultCode:
            widget.existing?.annualIncome?.code ??
            MoneyConstants.defaultCurrency,
      ),
      country: textOrNull(_country.text),
      state: textOrNull(_state.text),
      city: textOrNull(_city.text),
      aboutMe: textOrNull(_aboutMe.text),
      diet: _diet,
      gothram: textOrNull(_gothram.text),
      nakshatra: textOrNull(_nakshatra.text),
      bodyType: _bodyType,
      familyType: _familyType,
      familyValues: _familyValues,
      createdBy: _createdBy,
    );

    // Decided from the loaded profile, not from `widget.existing`: a lost
    // `extra` must never silently turn an edit into a create.
    final controller = ref.read(myProfileControllerProvider.notifier);
    final alreadyHasProfile =
        widget.existing != null ||
        ref.read(myProfileControllerProvider).value != null;
    if (alreadyHasProfile) {
      await controller.updateProfile(input);
    } else {
      await controller.create(input);
    }
    if (!mounted) return;
    final result = ref.read(myProfileControllerProvider);
    if (result.hasError) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            localizedErrorMessage(
              AppLocalizations.of(context),
              result.error!,
            ),
          ),
        ),
      );
    } else {
      // Explicit destination rather than pop(): after saving, the place to be
      // is your profile, whatever route happened to push this form.
      context.go('/profile');
    }
  }

  static const _stepCount = 6;
  late int _step = widget.initialStep.clamp(0, _stepCount - 1);
  late final _pageController = PageController(initialPage: _step);
  final _formKeys = List.generate(_stepCount, (_) => GlobalKey<FormState>());

  /// Only the current page is validated — a later step the customer has not
  /// reached yet must not block them, and an earlier one was already checked.
  void _next() {
    if (!(_formKeys[_step].currentState?.validate() ?? true)) return;
    if (_step == _stepCount - 1) {
      _submit();
      return;
    }
    _pageController.nextPage(
      duration: const Duration(milliseconds: 260),
      curve: Curves.easeOut,
    );
  }

  void _back() {
    if (_step == 0) {
      context.pop();
      return;
    }
    _pageController.previousPage(
      duration: const Duration(milliseconds: 260),
      curve: Curves.easeOut,
    );
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    // Agent-led mode: name, gender and date of birth are verified by the agent.
    final detailsEditable = ref
        .watch(currentEngagementPolicyProvider)
        .personalDetailsEditable;
    final saving = ref.watch(myProfileControllerProvider).isLoading;

    return AppScaffold(
      title: widget.existing == null
          ? l10n.editProfileCreateTitle
          : l10n.editProfileEditTitle,
      // A stepper, not one long scroll: the same shape as the create wizard, so
      // editing feels like the flow the customer already went through once.
      // Each step keeps its own Form key, so validation reports against the
      // page you are on rather than somewhere five screens away.
      body: Column(
        children: [
          _EditStepHeader(step: _step, stepCount: _stepCount),
          Expanded(
            child: PageView(
              controller: _pageController,
              physics: const NeverScrollableScrollPhysics(),
              onPageChanged: (i) => setState(() => _step = i),
              children: [
                Form(
                  key: _formKeys[0],
                  child: _EditStepPage(
                    icon: PhosphorIconsBold.identificationBadge,
                    title: l10n.profileSectionBasics,
                    subtitle: l10n.editProfileStepBasicsSubtitle,
                    children: [
                      if (!detailsEditable) ...[
                        _LockedDetailsHint(text: l10n.personalDetailsLockedHint),
                        const SizedBox(height: 16),
                      ],
                      TextFormField(
                        controller: _fullName,
                        readOnly: !detailsEditable,
                        keyboardType: TextInputType.name,
                        autovalidateMode: AutovalidateMode.onUserInteraction,
                        decoration: InputDecoration(
                          labelText: l10n.editProfileFullName,
                          prefixIcon: const Icon(PhosphorIconsBold.user),
                        ),
                        validator: (v) => Validators.fullName(v, l10n),
                      ),
                      const SizedBox(height: 16),
                      SegmentedButton<Gender>(
                        segments: [
                          ButtonSegment(
                            value: Gender.female,
                            label: Text(l10n.genderFemale),
                            icon: const Icon(PhosphorIconsBold.genderFemale),
                          ),
                          ButtonSegment(
                            value: Gender.male,
                            label: Text(l10n.genderMale),
                            icon: const Icon(PhosphorIconsBold.genderMale),
                          ),
                        ],
                        selected: {_gender},
                        onSelectionChanged: detailsEditable
                            ? (s) => setState(() => _gender = s.first)
                            : null,
                      ),
                      const SizedBox(height: 16),
                      InkWell(
                        borderRadius: BorderRadius.circular(14),
                        onTap: detailsEditable ? _pickDateOfBirth : null,
                        child: InputDecorator(
                          decoration: InputDecoration(
                            labelText: l10n.editProfileDateOfBirth,
                            prefixIcon: const Icon(PhosphorIconsBold.cake),
                          ),
                          child: Text(
                            _dateOfBirth == null
                                ? l10n.editProfileSelectDate
                                : formatApiDate(_dateOfBirth!),
                            style: TextStyle(
                              color: _dateOfBirth == null
                                  ? palette.textMuted
                                  : palette.textPrimary,
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(height: 16),
                      AppChoiceChips<MaritalStatus>(
                        value: _maritalStatus,
                        items: MaritalStatus.values,
                        itemLabel: (v) => v.label(l10n),
                        labelText: l10n.profileFieldMaritalStatus,
                        onChanged: (v) => setState(
                          () => _maritalStatus = v ?? _maritalStatus,
                        ),
                      ),
                    ],
                  ),
                ),
                Form(
                  key: _formKeys[1],
                  child: _EditStepPage(
                    icon: PhosphorIconsBold.flowerLotus,
                    title: l10n.profileSectionBackground,
                    subtitle: l10n.editProfileStepBackgroundSubtitle,
                    children: [
                      TextFormField(
                        controller: _height,
                        keyboardType: TextInputType.number,
                        autovalidateMode: AutovalidateMode.onUserInteraction,
                        decoration: InputDecoration(
                          labelText: l10n.editProfileHeightCm,
                          prefixIcon: const Icon(PhosphorIconsBold.ruler),
                          suffixIcon: FieldInfoButton(
                            title: l10n.profileFieldHeight,
                            message: l10n.editProfileHeightInfo,
                          ),
                        ),
                        validator: (v) => Validators.heightCm(v, l10n),
                      ),
                      const SizedBox(height: 12),
                      PlatformConfigTextField(
                        controller: _community,
                        category: PlatformConfigCategory.community,
                        label: l10n.profileFieldCommunity,
                      ),
                      const SizedBox(height: 12),
                      PlatformConfigTextField(
                        controller: _religion,
                        category: PlatformConfigCategory.religion,
                        label: l10n.profileFieldReligion,
                      ),
                      const SizedBox(height: 12),
                      PlatformConfigTextField(
                        controller: _motherTongue,
                        category: PlatformConfigCategory.motherTongue,
                        label: l10n.profileFieldMotherTongue,
                      ),
                      const SizedBox(height: 12),
                      TextFormField(
                        controller: _gothram,
                        decoration: InputDecoration(
                          labelText: l10n.editProfileGothramOptional,
                          prefixIcon: const Icon(PhosphorIconsBold.sparkle),
                          suffixIcon: FieldInfoButton(
                            title: l10n.profileFieldGothram,
                            message: l10n.editProfileGothramInfo,
                          ),
                        ),
                      ),
                      const SizedBox(height: 12),
                      TextFormField(
                        controller: _nakshatra,
                        decoration: InputDecoration(
                          labelText: l10n.editProfileNakshatraOptional,
                          prefixIcon: const Icon(PhosphorIconsBold.moon),
                          suffixIcon: FieldInfoButton(
                            title: l10n.profileFieldNakshatra,
                            message: l10n.editProfileNakshatraInfo,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                Form(
                  key: _formKeys[2],
                  child: _EditStepPage(
                    icon: PhosphorIconsBold.graduationCap,
                    title: l10n.profileSectionEducationCareer,
                    subtitle: l10n.editProfileStepCareerSubtitle,
                    children: [
                      PlatformConfigTextField(
                        controller: _education,
                        category: PlatformConfigCategory.education,
                        label: l10n.profileFieldEducation,
                      ),
                      const SizedBox(height: 12),
                      PlatformConfigTextField(
                        controller: _profession,
                        category: PlatformConfigCategory.profession,
                        label: l10n.profileFieldProfession,
                      ),
                      const SizedBox(height: 12),
                      TextFormField(
                        controller: _annualIncome,
                        keyboardType: TextInputType.number,
                        autovalidateMode: AutovalidateMode.onUserInteraction,
                        decoration: InputDecoration(
                          labelText: l10n.editProfileAnnualIncomeOptional,
                          prefixIcon: const Icon(PhosphorIconsBold.wallet),
                          suffixIcon: FieldInfoButton(
                            title: l10n.profileFieldAnnualIncome,
                            message: l10n.editProfileAnnualIncomeInfo,
                          ),
                        ),
                        validator: (v) => Validators.annualIncome(v, l10n),
                      ),
                    ],
                  ),
                ),
                Form(
                  key: _formKeys[3],
                  child: _EditStepPage(
                    icon: PhosphorIconsBold.mapPin,
                    title: l10n.profileSectionLocation,
                    subtitle: l10n.editProfileStepLocationSubtitle,
                    children: [
                      PlatformConfigTextField(
                        controller: _country,
                        category: PlatformConfigCategory.country,
                        label: l10n.profileFieldCountry,
                        prefixIcon: PhosphorIconsBold.globe,
                        autovalidateMode: AutovalidateMode.onUserInteraction,
                        validator: (v) => Validators.placeName(
                          v,
                          label: l10n.profileFieldCountry,
                          l10n: l10n,
                        ),
                      ),
                      const SizedBox(height: 12),
                      PlatformConfigTextField(
                        controller: _state,
                        category: PlatformConfigCategory.state,
                        label: l10n.profileFieldState,
                        parentController: _country,
                        prefixIcon: PhosphorIconsBold.mapTrifold,
                        autovalidateMode: AutovalidateMode.onUserInteraction,
                        validator: (v) => Validators.placeName(
                          v,
                          label: l10n.profileFieldState,
                          l10n: l10n,
                        ),
                      ),
                      const SizedBox(height: 12),
                      PlatformConfigTextField(
                        controller: _city,
                        category: PlatformConfigCategory.city,
                        label: l10n.profileFieldCity,
                        parentController: _state,
                        prefixIcon: PhosphorIconsBold.buildings,
                        autovalidateMode: AutovalidateMode.onUserInteraction,
                        validator: (v) => Validators.placeName(
                          v,
                          label: l10n.profileFieldCity,
                          l10n: l10n,
                        ),
                      ),
                    ],
                  ),
                ),
                Form(
                  key: _formKeys[4],
                  child: _EditStepPage(
                    icon: PhosphorIconsBold.tag,
                    title: l10n.editProfileStepLifestyleTitle,
                    subtitle: l10n.editProfileStepLifestyleSubtitle,
                    children: [
                      AppChoiceChips<Diet>(
                        value: _diet,
                        items: Diet.values,
                        itemLabel: (v) => v.label(l10n),
                        labelText: l10n.editProfileDietOptional,
                        onChanged: (v) => setState(() => _diet = v),
                        allowClear: true,
                      ),
                      const SizedBox(height: 12),
                      AppChoiceChips<BodyType>(
                        value: _bodyType,
                        items: BodyType.values,
                        itemLabel: (v) => v.label(l10n),
                        labelText: l10n.editProfileBodyTypeOptional,
                        onChanged: (v) => setState(() => _bodyType = v),
                        allowClear: true,
                      ),
                      const SizedBox(height: 12),
                      AppChoiceChips<FamilyType>(
                        value: _familyType,
                        items: FamilyType.values,
                        itemLabel: (v) => v.label(l10n),
                        labelText: l10n.editProfileFamilyTypeOptional,
                        onChanged: (v) => setState(() => _familyType = v),
                        allowClear: true,
                      ),
                      const SizedBox(height: 12),
                      AppChoiceChips<FamilyValues>(
                        value: _familyValues,
                        items: FamilyValues.values,
                        itemLabel: (v) => v.label(l10n),
                        labelText: l10n.editProfileFamilyValuesOptional,
                        onChanged: (v) => setState(() => _familyValues = v),
                        allowClear: true,
                      ),
                      const SizedBox(height: 12),
                      AppChoiceChips<CreatedBy>(
                        value: _createdBy,
                        items: CreatedBy.values,
                        itemLabel: (v) => v.label(l10n),
                        labelText: l10n.editProfileManagedByOptional,
                        onChanged: (v) => setState(() => _createdBy = v),
                        allowClear: true,
                      ),
                    ],
                  ),
                ),
                Form(
                  key: _formKeys[5],
                  child: _EditStepPage(
                    icon: PhosphorIconsBold.info,
                    title: l10n.profileSectionAbout,
                    subtitle: l10n.editProfileStepAboutSubtitle,
                    children: [
                      TextFormField(
                        controller: _aboutMe,
                        maxLines: 5,
                        maxLength: 500,
                        autovalidateMode: AutovalidateMode.onUserInteraction,
                        decoration: InputDecoration(
                          labelText: l10n.editProfileAboutMeOptional,
                          alignLabelWithHint: true,
                        ),
                        validator: (v) => Validators.aboutMe(v, l10n),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          _EditStepControls(
            step: _step,
            stepCount: _stepCount,
            saving: saving,
            onBack: _back,
            onNext: _next,
          ),
        ],
      ),
    );
  }
}

/// Progress chrome: which step you are on, and how much is left.
class _EditStepHeader extends StatelessWidget {
  const _EditStepHeader({required this.step, required this.stepCount});

  final int step;
  final int stepCount;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 12, 20, 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            l10n.editProfileStepOf(step + 1, stepCount),
            style: TextStyle(
              fontSize: 10,
              fontWeight: FontWeight.w800,
              letterSpacing: AppTypography.eyebrowLetterSpacing,
              color: palette.textMuted,
            ),
          ),
          const SizedBox(height: 8),
          ClipRRect(
            borderRadius: BorderRadius.circular(6),
            child: LinearProgressIndicator(
              value: (step + 1) / stepCount,
              minHeight: 5,
              backgroundColor: palette.border,
              valueColor: AlwaysStoppedAnimation(palette.kumkum),
            ),
          ),
        ],
      ),
    );
  }
}

/// One step's fields, under its own heading.
/// Shown above the name / gender / date of birth fields when the agent has
/// verified them and they can no longer be changed here.
class _LockedDetailsHint extends StatelessWidget {
  const _LockedDetailsHint({required this.text});

  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: palette.pasupuSoft,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          Icon(PhosphorIconsBold.lock, color: palette.kumkum, size: 18),
          const SizedBox(width: 10),
          Expanded(
            child: Text(text, style: TextStyle(color: palette.textSecondary)),
          ),
        ],
      ),
    );
  }
}

class _EditStepPage extends StatelessWidget {
  const _EditStepPage({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.children,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return ListView(
      padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
      children: [
        Row(
          children: [
            Container(
              width: 38,
              height: 38,
              decoration: BoxDecoration(
                color: palette.pasupuSoft,
                borderRadius: BorderRadius.circular(12),
              ),
              alignment: Alignment.center,
              child: Icon(icon, size: 19, color: palette.kumkum),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: Theme.of(context).textTheme.titleMedium
                        ?.copyWith(fontWeight: FontWeight.w800),
                  ),
                  Text(
                    subtitle,
                    style: TextStyle(
                      color: palette.textSecondary,
                      fontSize: 12.5,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
        const SizedBox(height: 20),
        ...children,
      ],
    );
  }
}

/// Back / Continue, pinned so the way forward is always reachable without
/// scrolling to the bottom of the fields.
class _EditStepControls extends StatelessWidget {
  const _EditStepControls({
    required this.step,
    required this.stepCount,
    required this.saving,
    required this.onBack,
    required this.onNext,
  });

  final int step;
  final int stepCount;
  final bool saving;
  final VoidCallback onBack;
  final VoidCallback onNext;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final isLast = step == stepCount - 1;

    return Container(
      padding: const EdgeInsets.fromLTRB(20, 12, 20, 20),
      decoration: BoxDecoration(
        color: palette.background,
        border: Border(top: BorderSide(color: palette.border)),
      ),
      child: SafeArea(
        top: false,
        child: Row(
          children: [
            // Flex, not a bare SizedBox(height:): a height-only SizedBox in a
            // Row hands the button w=Infinity, which OutlinedButton cannot lay
            // out — it threw during layout and the whole screen rendered blank.
            Expanded(
              child: SizedBox(
                height: 52,
                child: OutlinedButton(
                  onPressed: saving ? null : onBack,
                  child: Text(
                    step == 0 ? l10n.commonCancel : l10n.onboardingBack,
                  ),
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              flex: 2,
              child: PrimaryButton(
                label: isLast
                    ? l10n.editProfileSaveChanges
                    : l10n.editProfileContinue,
                loading: saving,
                onPressed: onNext,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
