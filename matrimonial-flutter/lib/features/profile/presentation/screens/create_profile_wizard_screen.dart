import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../onboarding/presentation/widgets/email_verification_sheet.dart';
import '../../../../core/money/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/field_info_button.dart';
import '../../../../core/util/validators.dart';
import '../../../../core/widgets/app_choice_chips.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../onboarding/domain/onboarding_models.dart';
import '../../../onboarding/providers/registration_controller.dart';
import '../../../platform_config/domain/platform_config_option.dart';
import '../../domain/profile.dart';
import '../../domain/profile_enums.dart';
import '../widgets/platform_config_text_field.dart';
import 'crop_photo_screen.dart';

/// New-member registration, walked step by step by category (rather than one
/// long form). The first step collects the account details (mobile, email,
/// optional referral code); the last captures a live camera selfie as a
/// lightweight "is there really a person behind this profile" check and the
/// terms acceptance. Nothing is created here directly: the answers are
/// submitted to the onboarding service against [submissionId], which creates
/// the account and profile on approval. Editing an existing profile still uses
/// the single-page EditProfileScreen.
class CreateProfileWizardScreen extends ConsumerStatefulWidget {
  const CreateProfileWizardScreen({
    super.key,
    required this.submissionId,
    required this.onFinished,
    this.correctionNote,
  });

  /// The onboarding submission these answers belong to.
  final String submissionId;

  /// Called with the server's answer once the submission has been submitted.
  final ValueChanged<OnboardingSubmission> onFinished;

  /// What a reviewer asked the applicant to fix, if the submission was
  /// returned for correction.
  final String? correctionNote;

  @override
  ConsumerState<CreateProfileWizardScreen> createState() =>
      _CreateProfileWizardScreenState();
}

class _CreateProfileWizardScreenState
    extends ConsumerState<CreateProfileWizardScreen> {
  final _pageController = PageController();
  int _step = 0;
  static const _stepCount = 8;

  // One Form per step (steps 0-6 have fields to validate; step 7 is the
  // selfie capture, handled separately in _finish()) so validating the
  // current step never also flags fields on pages the user hasn't reached.
  final _formKeys = List.generate(7, (_) => GlobalKey<FormState>());

  final _mobile = TextEditingController();
  final _email = TextEditingController();
  final _referral = TextEditingController();
  final _fullName = TextEditingController();
  final _height = TextEditingController();
  final _community = TextEditingController();
  final _religion = TextEditingController();
  final _motherTongue = TextEditingController();
  final _gothram = TextEditingController();
  final _nakshatra = TextEditingController();
  final _education = TextEditingController();
  final _profession = TextEditingController();
  final _annualIncome = TextEditingController();
  final _country = TextEditingController();
  final _state = TextEditingController();
  final _city = TextEditingController();
  final _aboutMe = TextEditingController();

  Gender _gender = Gender.female;
  DateTime? _dateOfBirth;
  MaritalStatus _maritalStatus = MaritalStatus.neverMarried;
  Diet? _diet;
  BodyType? _bodyType;
  FamilyType? _familyType;
  FamilyValues? _familyValues;
  CreatedBy? _createdBy;

  Uint8List? _selfieBytes;
  bool _acceptTerms = false;
  bool _submitting = false;

  @override
  void dispose() {
    _pageController.dispose();
    for (final c in [
      _mobile,
      _email,
      _referral,
      _fullName,
      _height,
      _community,
      _religion,
      _motherTongue,
      _gothram,
      _nakshatra,
      _education,
      _profession,
      _annualIncome,
      _country,
      _state,
      _city,
      _aboutMe,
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

  Future<void> _captureSelfie() async {
    final picker = ImagePicker();
    final picked = await picker.pickImage(
      source: ImageSource.camera,
      preferredCameraDevice: CameraDevice.front,
      imageQuality: 85,
    );
    if (picked == null) return;
    final rawBytes = await picked.readAsBytes();
    if (!mounted) return;

    final cropped = await Navigator.of(context).push<Uint8List>(
      MaterialPageRoute(builder: (_) => CropPhotoScreen(imageBytes: rawBytes)),
    );
    if (cropped == null) return;
    setState(() => _selfieBytes = cropped);
  }

  /// Runs this step's Form validators, which paint inline errorText on
  /// whichever field(s) failed — so the user always sees exactly what's
  /// wrong, not just a generic "can't continue" message.
  bool _validateStep(int step) {
    if (step >= _formKeys.length) return true;
    return _formKeys[step].currentState?.validate() ?? true;
  }

  void _next() {
    if (!_validateStep(_step)) return;
    if (_step == 1 && _dateOfBirth == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            AppLocalizations.of(context).createProfileSelectDobToContinue,
          ),
        ),
      );
      return;
    }
    if (_step == _stepCount - 1) {
      _finish();
      return;
    }
    _pageController.nextPage(
      duration: const Duration(milliseconds: 300),
      curve: Curves.easeInOutCubic,
    );
  }

  void _back() {
    if (_step == 0) {
      context.go('/login');
      return;
    }
    _pageController.previousPage(
      duration: const Duration(milliseconds: 300),
      curve: Curves.easeInOutCubic,
    );
  }

  Future<void> _finish() async {
    final l10n = AppLocalizations.of(context);
    if (_selfieBytes == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(l10n.createProfileTakeLivePhotoPrompt)),
      );
      return;
    }
    if (!_acceptTerms) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(l10n.registerAcceptTermsRequired)));
      return;
    }
    setState(() => _submitting = true);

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
      annualIncome: Money.fromJson(parseIntOrNull(_annualIncome.text)),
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

    final registration = ref.read(registrationControllerProvider.notifier);
    var result = await registration.submit(
      submissionId: widget.submissionId,
      answers: ApplicantAnswers(
        mobile: _mobile.text.trim(),
        email: _email.text.trim(),
        referralCode: textOrNull(_referral.text),
        profile: input,
      ),
      selfie: _selfieBytes!,
    );
    if (!mounted) return;
    // The server only accepts a sign-up whose email was proved with a code: ask
    // for it now, then submit the same (already saved) answers again.
    if (result == null &&
        ref.read(registrationControllerProvider).emailNotVerified) {
      final token = await showEmailVerificationSheet(
        context,
        email: _email.text.trim(),
      );
      if (!mounted) return;
      if (token != null) {
        result = await registration.submitWithEmailToken(
          submissionId: widget.submissionId,
          verificationToken: token,
        );
        if (!mounted) return;
      }
    }
    setState(() => _submitting = false);
    if (result == null) {
      final error = ref.read(registrationControllerProvider).errorMessage;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(error ?? l10n.registerSubmitFailed)),
      );
      return;
    }
    widget.onFinished(result);
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          Container(
            decoration: const BoxDecoration(
              gradient: LinearGradient(
                colors: [
                  AppColors.kumkumDark,
                  AppColors.kumkum,
                  AppColors.pasupuDark,
                ],
                stops: [0, 0.6, 1],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
            ),
            child: SafeArea(
              bottom: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(4, 4, 20, 22),
                child: Column(
                  children: [
                    Row(
                      children: [
                        IconButton(
                          onPressed: _back,
                          icon: const Icon(
                            PhosphorIconsBold.arrowLeft,
                            color: Colors.white,
                          ),
                        ),
                        Expanded(
                          child: Text(
                            l10n.createProfileTitle,
                            style: const TextStyle(
                              color: Colors.white,
                              fontSize: 18,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                        Text(
                          l10n.createProfileStepOf(_step + 1, _stepCount),
                          style: TextStyle(
                            color: Colors.white.withValues(alpha: 0.85),
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 14),
                    ClipRRect(
                      borderRadius: BorderRadius.circular(6),
                      child: LinearProgressIndicator(
                        value: (_step + 1) / _stepCount,
                        minHeight: 6,
                        backgroundColor: Colors.white.withValues(alpha: 0.25),
                        valueColor: const AlwaysStoppedAnimation(Colors.white),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
          Expanded(
            child: ClipRRect(
              borderRadius: const BorderRadius.vertical(
                top: Radius.circular(28),
              ),
              child: Container(
                color: palette.background,
                child: PageView(
                  controller: _pageController,
                  physics: const NeverScrollableScrollPhysics(),
                  onPageChanged: (i) => setState(() => _step = i),
                  children: [
                    Form(
                      key: _formKeys[0],
                      child: _StepPage(
                        icon: PhosphorIconsBold.deviceMobile,
                        title: l10n.registerAccountStepTitle,
                        subtitle: l10n.registerAccountStepSubtitle,
                        children: [
                          if (widget.correctionNote != null &&
                              widget.correctionNote!.isNotEmpty) ...[
                            Text(
                              l10n.registerCorrectionNote(
                                widget.correctionNote!,
                              ),
                              style: TextStyle(color: palette.error),
                            ),
                            const SizedBox(height: 16),
                          ],
                          TextFormField(
                            controller: _mobile,
                            keyboardType: TextInputType.number,
                            maxLength: 10,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
                            inputFormatters: [
                              FilteringTextInputFormatter.digitsOnly,
                            ],
                            decoration: InputDecoration(
                              labelText: l10n.loginMobileLabel,
                              prefixText: '+91 ',
                              counterText: '',
                              prefixIcon: const Icon(
                                PhosphorIconsBold.deviceMobile,
                              ),
                            ),
                            validator: (v) => Validators.mobile(v, l10n),
                          ),
                          const SizedBox(height: 16),
                          TextFormField(
                            controller: _email,
                            keyboardType: TextInputType.emailAddress,
                            autofillHints: const [AutofillHints.email],
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
                            decoration: InputDecoration(
                              labelText: l10n.commonEmail,
                              prefixIcon: const Icon(
                                PhosphorIconsBold.envelopeSimple,
                              ),
                            ),
                            validator: (v) => Validators.email(v, l10n),
                          ),
                          const SizedBox(height: 16),
                          TextFormField(
                            controller: _referral,
                            textCapitalization: TextCapitalization.characters,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
                            decoration: InputDecoration(
                              labelText: l10n.registerReferralCodeOptional,
                              prefixIcon: const Icon(PhosphorIconsBold.gift),
                            ),
                            validator: (v) => Validators.referralCode(v, l10n),
                          ),
                        ],
                      ),
                    ),
                    Form(
                      key: _formKeys[1],
                      child: _StepPage(
                        icon: PhosphorIconsBold.identificationBadge,
                        title: l10n.createProfileBasicsTitle,
                        subtitle: l10n.createProfileBasicsSubtitle,
                        children: [
                          TextFormField(
                            controller: _fullName,
                            keyboardType: TextInputType.name,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
                            decoration: InputDecoration(
                              labelText: l10n.editProfileFullName,
                              prefixIcon: const Icon(PhosphorIconsBold.user),
                            ),
                            validator: (v) => Validators.fullName(v, l10n),
                          ),
                          const SizedBox(height: 18),
                          Row(
                            children: [
                              Expanded(
                                child: _GenderChip(
                                  label: l10n.genderFemale,
                                  icon: PhosphorIconsBold.genderFemale,
                                  selected: _gender == Gender.female,
                                  onTap: () =>
                                      setState(() => _gender = Gender.female),
                                ),
                              ),
                              const SizedBox(width: 12),
                              Expanded(
                                child: _GenderChip(
                                  label: l10n.genderMale,
                                  icon: PhosphorIconsBold.genderMale,
                                  selected: _gender == Gender.male,
                                  onTap: () =>
                                      setState(() => _gender = Gender.male),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 18),
                          InkWell(
                            borderRadius: BorderRadius.circular(14),
                            onTap: _pickDateOfBirth,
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
                      key: _formKeys[2],
                      child: _StepPage(
                        icon: PhosphorIconsBold.flowerLotus,
                        title: l10n.createProfileCommunityFaithTitle,
                        subtitle: l10n.createProfileCommunityFaithSubtitle,
                        children: [
                          PlatformConfigTextField(
                            controller: _community,
                            category: PlatformConfigCategory.community,
                            label: l10n.profileFieldCommunity,
                          ),
                          const SizedBox(height: 16),
                          PlatformConfigTextField(
                            controller: _religion,
                            category: PlatformConfigCategory.religion,
                            label: l10n.profileFieldReligion,
                          ),
                          const SizedBox(height: 16),
                          PlatformConfigTextField(
                            controller: _motherTongue,
                            category: PlatformConfigCategory.motherTongue,
                            label: l10n.profileFieldMotherTongue,
                          ),
                          const SizedBox(height: 16),
                          TextField(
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
                          const SizedBox(height: 16),
                          TextField(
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
                      key: _formKeys[3],
                      child: _StepPage(
                        icon: PhosphorIconsBold.graduationCap,
                        title: l10n.profileSectionEducationCareer,
                        subtitle: l10n.editProfileStepCareerSubtitle,
                        children: [
                          PlatformConfigTextField(
                            controller: _education,
                            category: PlatformConfigCategory.education,
                            label: l10n.profileFieldEducation,
                          ),
                          const SizedBox(height: 16),
                          PlatformConfigTextField(
                            controller: _profession,
                            category: PlatformConfigCategory.profession,
                            label: l10n.profileFieldProfession,
                          ),
                          const SizedBox(height: 16),
                          TextFormField(
                            controller: _annualIncome,
                            keyboardType: TextInputType.number,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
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
                      key: _formKeys[4],
                      child: _StepPage(
                        icon: PhosphorIconsBold.mapPin,
                        title: l10n.createProfileLocationTitle,
                        subtitle: l10n.createProfileLocationSubtitle,
                        children: [
                          PlatformConfigTextField(
                            controller: _country,
                            category: PlatformConfigCategory.country,
                            label: l10n.profileFieldCountry,
                            prefixIcon: PhosphorIconsBold.globe,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
                            validator: (v) => Validators.placeName(
                              v,
                              label: l10n.profileFieldCountry,
                              l10n: l10n,
                            ),
                          ),
                          const SizedBox(height: 16),
                          PlatformConfigTextField(
                            controller: _state,
                            category: PlatformConfigCategory.state,
                            label: l10n.profileFieldState,
                            parentController: _country,
                            prefixIcon: PhosphorIconsBold.mapTrifold,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
                            validator: (v) => Validators.placeName(
                              v,
                              label: l10n.profileFieldState,
                              l10n: l10n,
                            ),
                          ),
                          const SizedBox(height: 16),
                          PlatformConfigTextField(
                            controller: _city,
                            category: PlatformConfigCategory.city,
                            label: l10n.profileFieldCity,
                            parentController: _state,
                            prefixIcon: PhosphorIconsBold.buildings,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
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
                      key: _formKeys[5],
                      child: _StepPage(
                        icon: PhosphorIconsBold.tag,
                        title: l10n.editProfileStepLifestyleTitle,
                        subtitle: l10n.editProfileStepLifestyleSubtitle,
                        children: [
                          TextFormField(
                            controller: _height,
                            keyboardType: TextInputType.number,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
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
                          const SizedBox(height: 16),
                          AppChoiceChips<Diet>(
                            value: _diet,
                            items: Diet.values,
                            itemLabel: (v) => v.label(l10n),
                            labelText: l10n.editProfileDietOptional,
                            onChanged: (v) => setState(() => _diet = v),
                            allowClear: true,
                          ),
                          const SizedBox(height: 16),
                          AppChoiceChips<BodyType>(
                            value: _bodyType,
                            items: BodyType.values,
                            itemLabel: (v) => v.label(l10n),
                            labelText: l10n.editProfileBodyTypeOptional,
                            onChanged: (v) => setState(() => _bodyType = v),
                            allowClear: true,
                          ),
                          const SizedBox(height: 16),
                          AppChoiceChips<FamilyType>(
                            value: _familyType,
                            items: FamilyType.values,
                            itemLabel: (v) => v.label(l10n),
                            labelText: l10n.editProfileFamilyTypeOptional,
                            onChanged: (v) => setState(() => _familyType = v),
                            allowClear: true,
                          ),
                          const SizedBox(height: 16),
                          AppChoiceChips<FamilyValues>(
                            value: _familyValues,
                            items: FamilyValues.values,
                            itemLabel: (v) => v.label(l10n),
                            labelText: l10n.editProfileFamilyValuesOptional,
                            onChanged: (v) => setState(() => _familyValues = v),
                            allowClear: true,
                          ),
                          const SizedBox(height: 16),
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
                      key: _formKeys[6],
                      child: _StepPage(
                        icon: PhosphorIconsBold.info,
                        title: l10n.createProfileAboutYouTitle,
                        subtitle: l10n.createProfileAboutYouSubtitle,
                        children: [
                          TextFormField(
                            controller: _aboutMe,
                            maxLines: 6,
                            maxLength: 500,
                            autovalidateMode:
                                AutovalidateMode.onUserInteraction,
                            decoration: InputDecoration(
                              labelText: l10n.editProfileAboutMeOptional,
                              alignLabelWithHint: true,
                            ),
                            validator: (v) => Validators.aboutMe(v, l10n),
                          ),
                        ],
                      ),
                    ),
                    _StepPage(
                      icon: PhosphorIconsBold.camera,
                      title: l10n.createProfileSelfieTitle,
                      subtitle: l10n.createProfileSelfieSubtitle,
                      children: [
                        Center(
                          child: GestureDetector(
                            onTap: _captureSelfie,
                            child: Container(
                              width: 188,
                              height: 188,
                              padding: const EdgeInsets.all(5),
                              decoration: BoxDecoration(
                                shape: BoxShape.circle,
                                gradient: LinearGradient(
                                  begin: Alignment.topLeft,
                                  end: Alignment.bottomRight,
                                  colors: [palette.kumkum, palette.pasupu],
                                ),
                                boxShadow: [
                                  BoxShadow(
                                    color: palette.kumkum.withValues(
                                      alpha: 0.25,
                                    ),
                                    blurRadius: 20,
                                    offset: const Offset(0, 10),
                                  ),
                                ],
                              ),
                              child: Container(
                                clipBehavior: Clip.antiAlias,
                                decoration: BoxDecoration(
                                  shape: BoxShape.circle,
                                  color: palette.pasupuSoft,
                                  border: Border.all(
                                    color: palette.card,
                                    width: 4,
                                  ),
                                ),
                                child: _selfieBytes == null
                                    ? Icon(
                                        PhosphorIconsBold.cameraPlus,
                                        size: 48,
                                        color: palette.kumkum,
                                      )
                                    : Image.memory(
                                        _selfieBytes!,
                                        fit: BoxFit.cover,
                                      ),
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(height: 18),
                        Center(
                          child: OutlinedButton.icon(
                            onPressed: _captureSelfie,
                            icon: const Icon(PhosphorIconsBold.camera),
                            label: Text(
                              _selfieBytes == null
                                  ? l10n.createProfileTakeLivePhoto
                                  : l10n.createProfileRetakePhoto,
                            ),
                          ),
                        ),
                        const SizedBox(height: 20),
                        Container(
                          padding: const EdgeInsets.all(14),
                          decoration: BoxDecoration(
                            color: palette.pasupuSoft,
                            borderRadius: BorderRadius.circular(14),
                          ),
                          child: Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Icon(
                                PhosphorIconsBold.lock,
                                size: 18,
                                color: palette.kumkum,
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                child: Text(
                                  l10n.createProfilePhotoBlurredNotice,
                                  style: AppTypography.relaxed(
                                    TextStyle(
                                      fontSize: 12.5,
                                      color: palette.textSecondary,
                                    ),
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 12),
                        CheckboxListTile(
                          value: _acceptTerms,
                          contentPadding: EdgeInsets.zero,
                          controlAffinity: ListTileControlAffinity.leading,
                          title: Text(l10n.registerAcceptTerms),
                          onChanged: (v) =>
                              setState(() => _acceptTerms = v ?? false),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 12, 20, 20),
            child: PrimaryButton(
              label: _step == _stepCount - 1
                  ? l10n.registerSubmitButton
                  : l10n.editProfileContinue,
              loading: _submitting,
              onPressed: _next,
            ),
          ),
        ],
      ),
    );
  }
}

class _StepPage extends StatelessWidget {
  const _StepPage({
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
      padding: const EdgeInsets.fromLTRB(20, 24, 20, 20),
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 52,
              height: 52,
              decoration: BoxDecoration(
                color: palette.pasupuSoft,
                borderRadius: BorderRadius.circular(16),
              ),
              alignment: Alignment.center,
              child: Icon(icon, color: palette.kumkum, size: 26),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: Theme.of(context).textTheme.titleLarge
                        ?.copyWith(fontWeight: FontWeight.w700),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    subtitle,
                    style: AppTypography.relaxed(
                      TextStyle(color: palette.textSecondary, fontSize: 13),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
        const SizedBox(height: 24),
        Container(
          padding: const EdgeInsets.all(18),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(color: palette.border),
            boxShadow: [
              BoxShadow(
                color: Colors.black.withValues(alpha: 0.04),
                blurRadius: 18,
                offset: const Offset(0, 8),
              ),
            ],
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: children,
          ),
        ),
      ],
    );
  }
}

class _GenderChip extends StatelessWidget {
  const _GenderChip({
    required this.label,
    required this.icon,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return InkWell(
      borderRadius: BorderRadius.circular(16),
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 180),
        padding: const EdgeInsets.symmetric(vertical: 14),
        decoration: BoxDecoration(
          gradient: selected
              ? LinearGradient(colors: [palette.kumkum, palette.pasupu])
              : null,
          color: selected ? null : palette.background,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(
            color: selected ? Colors.transparent : palette.border,
          ),
          boxShadow: selected
              ? [
                  BoxShadow(
                    color: palette.kumkum.withValues(alpha: 0.28),
                    blurRadius: 12,
                    offset: const Offset(0, 6),
                  ),
                ]
              : null,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(
              icon,
              size: 26,
              color: selected ? Colors.white : palette.textSecondary,
            ),
            const SizedBox(height: 6),
            Text(
              label,
              style: TextStyle(
                fontWeight: FontWeight.w700,
                color: selected ? Colors.white : palette.textPrimary,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
