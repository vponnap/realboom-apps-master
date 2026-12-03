import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/phone_country_picker.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../data/onboarding_constants.dart';
import '../../data/onboarding_models.dart';
import '../../data/onboarding_repository.dart';
import '../widgets/document_input.dart';

/// Renders whatever step/field tree an admin published for [onboardingType] (see
/// AdminOnboardingSchemaController on the backend) — this screen has no field list of its own.
/// Reached right after registration with a submission already created (see RegisterScreen);
/// [submissionId] is patched incrementally per step and finalized with submit() on the last step.
class OnboardingFormScreen extends ConsumerStatefulWidget {
  const OnboardingFormScreen({
    super.key,
    required this.onboardingType,
    required this.submissionId,
    this.onFinished,
    this.initialAnswers = const {},
    this.correctionNote,
  });

  final String onboardingType;
  final String submissionId;

  /// Answers already saved on this submission -- pre-fills the form when the applicant comes back
  /// to correct something (a failed account creation, a rejected submission, a resumed draft).
  final Map<String, dynamic> initialAnswers;

  /// What a reviewer asked the applicant to fix, shown above the form; null when nothing was sent back.
  final String? correctionNote;
  final ValueChanged<OnboardingSubmission>? onFinished;

  @override
  ConsumerState<OnboardingFormScreen> createState() => _OnboardingFormScreenState();
}

class _OnboardingFormScreenState extends ConsumerState<OnboardingFormScreen> {
  OnboardingSchema? _schema;
  String? _loadError;
  bool _loading = true;
  bool _submitting = false;
  int _stepIndex = 0;
  final Map<String, dynamic> _answers = {};
  final Map<String, String> _fieldErrors = {};

  @override
  void initState() {
    super.initState();
    _answers.addAll(widget.initialAnswers);
    _loadSchema();
  }

  Future<void> _loadSchema() async {
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      final schema = await ref.read(onboardingRepositoryProvider).getActiveSchema(widget.onboardingType);
      if (!mounted) return;
      setState(() {
        _schema = schema;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        // No onboarding type/schema has been published for this type yet — treat as "nothing to
        // fill in" rather than a hard failure, so the user isn't blocked by an admin-side gap.
        _loadError = e.toString();
        _loading = false;
      });
    }
  }

  List<OnboardingSchemaStep> get _steps => _schema?.steps ?? const [];

  bool _validateStep(OnboardingSchemaStep step) {
    final errors = <String, String>{};
    for (final field in step.fields) {
      final value = _answers[field.key];
      final isEmpty = value == null ||
          (value is String && value.trim().isEmpty) ||
          (field.type == OnboardingFieldType.checkbox && value != true);
      if (field.required && isEmpty) {
        errors[field.key] = '${field.label} is required.';
        continue;
      }
      if (isEmpty || value is! String) continue;
      final text = value.trim();
      final minLength = field.minLength;
      final maxLength = field.maxLength;
      final pattern = field.pattern ??
          switch (field.type) {
            OnboardingFieldType.email => kOnboardingEmailPattern,
            _ => null,
          };
      final builtInError = switch (field.type) {
        OnboardingFieldType.phone => kOnboardingPhoneError,
        OnboardingFieldType.email => kOnboardingEmailError,
        _ => null,
      };
      if (minLength != null && text.length < minLength) {
        errors[field.key] = '${field.label} must be at least $minLength characters.';
      } else if (maxLength != null && text.length > maxLength) {
        errors[field.key] = '${field.label} must be at most $maxLength characters.';
      } else if (field.type == OnboardingFieldType.phone &&
          (field.pattern == null || field.pattern!.isEmpty) &&
          !PhoneNumbers.isValid(text)) {
        errors[field.key] = field.patternErrorMessage ?? kOnboardingPhoneError;
      } else if (pattern != null && pattern.isNotEmpty && !RegExp(pattern).hasMatch(text)) {
        errors[field.key] = field.patternErrorMessage ?? builtInError ?? '${field.label} is invalid.';
      }
    }
    setState(() => _fieldErrors..clear()..addAll(errors));
    return errors.isEmpty;
  }

  Future<void> _next() async {
    final step = _steps[_stepIndex];
    if (!_validateStep(step)) return;

    setState(() => _submitting = true);
    try {
      await ref.read(onboardingRepositoryProvider).patchAnswers(
            type: widget.onboardingType,
            submissionId: widget.submissionId,
            answers: _answers,
          );
      if (!mounted) return;
      if (_stepIndex == _steps.length - 1) {
        final result = await ref.read(onboardingRepositoryProvider).submit(
              type: widget.onboardingType,
              submissionId: widget.submissionId,
            );
        if (!mounted) return;
        if (result.status == 'REJECTED') {
          // Server-side validation failed -- stay on the form (answers intact) and say why.
          _showError(result.rejectionReason ?? 'Please check your answers and try again.');
          return;
        }
        widget.onFinished?.call(result);
      } else {
        setState(() => _stepIndex += 1);
      }
    } catch (e) {
      if (!mounted) return;
      _showError(e.toString().replaceFirst('Exception: ', ''));
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  /// Sends a picked document to the onboarding service (which files it in DMS) and returns the
  /// DMS document id to keep as the field's answer.
  Future<String> _uploadDocument(OnboardingSchemaField field, Uint8List bytes, String fileName) async {
    return ref.read(onboardingRepositoryProvider).uploadDocument(
          type: widget.onboardingType,
          submissionId: widget.submissionId,
          fieldKey: field.key,
          bytes: bytes,
          fileName: fileName,
        );
  }

  void _showError(String message) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(
        content: Text(message),
        backgroundColor: context.palette.error,
        behavior: SnackBarBehavior.floating,
      ));
  }

  /// Admin hasn't published a schema for this type at all -- nothing was ever submitted, so
  /// there's no real SubmissionResponse to report. Synthesizes a minimal IN_PROGRESS one purely
  /// so the caller's onFinished signature has something to switch on (treated the same as "not
  /// yet approved, come back later").
  void _callFinishedWithNoSchema() {
    widget.onFinished?.call(OnboardingSubmission(
      id: widget.submissionId,
      typeCode: widget.onboardingType,
      schemaVersion: 0,
      subjectId: null,
      status: 'IN_PROGRESS',
      answers: const {},
    ));
  }

  void _back() {
    if (_stepIndex == 0) {
      context.canPop() ? context.pop() : context.go('/login');
      return;
    }
    _fieldErrors.clear();
    setState(() => _stepIndex -= 1);
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;

    if (_loading) {
      return Scaffold(
        backgroundColor: palette.background,
        body: const Center(child: CircularProgressIndicator()),
      );
    }

    if (_loadError != null || _steps.isEmpty) {
      return Scaffold(
        backgroundColor: palette.background,
        body: Column(
          children: [
            AppScreenHeader(title: 'Onboarding', onBack: _callFinishedWithNoSchema),
            Expanded(
              child: Center(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(Icons.info_outline_rounded, color: palette.textSecondary, size: 40),
                      const SizedBox(height: 12),
                      Text(
                        'There\'s nothing to fill in right now.',
                        textAlign: TextAlign.center,
                        style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w700),
                      ),
                      const SizedBox(height: 20),
                      PrimaryButton(label: 'Continue', onPressed: _callFinishedWithNoSchema),
                    ],
                  ),
                ),
              ),
            ),
          ],
        ),
      );
    }

    final step = _steps[_stepIndex];
    final isLastStep = _stepIndex == _steps.length - 1;

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          AppScreenHeader(
            title: step.title.isEmpty ? 'Onboarding' : step.title,
            subtitle: 'Step ${_stepIndex + 1} of ${_steps.length}',
            onBack: _back,
            showNotificationAction: false,
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 20),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(4),
              child: LinearProgressIndicator(
                value: (_stepIndex + 1) / _steps.length,
                minHeight: 6,
                backgroundColor: palette.backgroundSoft,
                color: palette.primary,
              ),
            ),
          ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(20, 8, 20, 24),
              children: [
                if (widget.correctionNote != null && widget.correctionNote!.trim().isNotEmpty)
                  _CorrectionBanner(note: widget.correctionNote!.trim()),
                for (final field in step.fields) ...[
                  _OnboardingFieldInput(
                    // Per-field key: without it Flutter reuses the previous step's text field
                    // state in the same slot, so earlier answers leak into later steps.
                    key: ValueKey('${step.key}/${field.key}'),
                    field: field,
                    onUploadDocument: _uploadDocument,
                    value: _answers[field.key],
                    error: _fieldErrors[field.key],
                    onChanged: (value) => setState(() {
                      _answers[field.key] = value;
                      _fieldErrors.remove(field.key);
                    }),
                  ),
                  const SizedBox(height: 16),
                ],
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
            child: Row(
              children: [
                if (_stepIndex > 0) ...[
                  Expanded(
                    child: OutlinedButton(
                      onPressed: _submitting ? null : _back,
                      style: OutlinedButton.styleFrom(minimumSize: const Size.fromHeight(52)),
                      child: const Text('Previous'),
                    ),
                  ),
                  const SizedBox(width: 12),
                ],
                Expanded(
                  child: PrimaryButton(
                    label: isLastStep ? 'Submit' : 'Next',
                    isLoading: _submitting,
                    onPressed: _submitting ? null : _next,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _OnboardingFieldInput extends StatelessWidget {
  const _OnboardingFieldInput({
    super.key,
    required this.field,
    required this.onUploadDocument,
    required this.value,
    required this.error,
    required this.onChanged,
  });

  final OnboardingSchemaField field;
  final Future<String> Function(OnboardingSchemaField field, Uint8List bytes, String fileName) onUploadDocument;
  final dynamic value;
  final String? error;
  final ValueChanged<dynamic> onChanged;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final label = field.required ? '${field.label} *' : field.label;

    switch (field.type) {
      case OnboardingFieldType.checkbox:
        // Material wrapper: CheckboxListTile paints its background/ink splashes on the nearest
        // Material ancestor -- without this, an ancestor DecoratedBox elsewhere on this screen
        // hides them (Flutter's own debug warning for a bare ListTile in this position).
        return Material(
          color: Colors.transparent,
          child: CheckboxListTile(
            value: value == true,
            onChanged: (v) => onChanged(v ?? false),
            title: Text(label, style: TextStyle(color: palette.textPrimary)),
            subtitle: error != null ? Text(error!, style: TextStyle(color: palette.error)) : null,
            controlAffinity: ListTileControlAffinity.leading,
            contentPadding: EdgeInsets.zero,
          ),
        );

      case OnboardingFieldType.select:
        return DropdownButtonFormField<String>(
          initialValue: value as String?,
          decoration: InputDecoration(labelText: label, errorText: error),
          items: field.options
              .map((option) => DropdownMenuItem(value: option, child: Text(option)))
              .toList(),
          onChanged: onChanged,
        );

      case OnboardingFieldType.date:
        return _DateInput(label: label, error: error, value: value as String?, onChanged: onChanged);

      case OnboardingFieldType.document:
        return DocumentInput(
          label: label,
          error: error,
          value: value as String?,
          onChanged: onChanged,
          upload: (bytes, fileName) => onUploadDocument(field, bytes, fileName),
        );

      case OnboardingFieldType.number:
        return TextFormField(
          initialValue: value?.toString(),
          keyboardType: TextInputType.number,
          decoration: InputDecoration(labelText: label, errorText: error),
          onChanged: onChanged,
        );

      case OnboardingFieldType.phone:
        // Any country; the value stored (and submitted) is E.164.
        return _OnboardingPhoneInput(
          key: ValueKey('phone-${field.key}'),
          label: label,
          error: error,
          value: value?.toString(),
          onChanged: onChanged,
        );

      case OnboardingFieldType.email:
      case OnboardingFieldType.currency:
      case OnboardingFieldType.text:
      case OnboardingFieldType.unknown:
        return TextFormField(
          initialValue: value?.toString(),
          keyboardType: switch (field.type) {
            OnboardingFieldType.email => TextInputType.emailAddress,
            OnboardingFieldType.currency => const TextInputType.numberWithOptions(decimal: true),
            _ => TextInputType.text,
          },
          decoration: InputDecoration(labelText: label, errorText: error),
          onChanged: onChanged,
        );
    }
  }
}

/// PHONE field: country selector + national digits, reporting E.164.
class _OnboardingPhoneInput extends StatefulWidget {
  const _OnboardingPhoneInput({
    super.key,
    required this.label,
    required this.error,
    required this.value,
    required this.onChanged,
  });

  final String label;
  final String? error;
  final String? value;
  final ValueChanged<dynamic> onChanged;

  @override
  State<_OnboardingPhoneInput> createState() => _OnboardingPhoneInputState();
}

class _OnboardingPhoneInputState extends State<_OnboardingPhoneInput> {
  late final PhoneFieldController _phone =
      PhoneFieldController(initialValue: widget.value);

  @override
  void initState() {
    super.initState();
    _phone.addListener(_report);
    _phone.text.addListener(_report);
  }

  void _report() => widget.onChanged(_phone.e164);

  @override
  void dispose() {
    _phone.text.removeListener(_report);
    _phone.removeListener(_report);
    _phone.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return PhoneNumberField(
      controller: _phone,
      decoration: InputDecoration(
        labelText: widget.label,
        errorText: widget.error,
      ),
    );
  }
}

class _DateInput extends StatelessWidget {
  const _DateInput({required this.label, required this.error, required this.value, required this.onChanged});

  final String label;
  final String? error;
  final String? value;
  final ValueChanged<dynamic> onChanged;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: () async {
        final picked = await showDatePicker(
          context: context,
          initialDate: DateTime.tryParse(value ?? '') ?? DateTime.now(),
          firstDate: DateTime(1900),
          lastDate: DateTime(2100),
        );
        if (picked != null) {
          onChanged('${picked.year.toString().padLeft(4, '0')}-'
              '${picked.month.toString().padLeft(2, '0')}-'
              '${picked.day.toString().padLeft(2, '0')}');
        }
      },
      child: InputDecorator(
        decoration: InputDecoration(labelText: label, errorText: error),
        child: Text(value ?? 'Select date'),
      ),
    );
  }
}


/// Shown on top of the form when a reviewer sent the application back: what the applicant has to fix.
class _CorrectionBanner extends StatelessWidget {
  const _CorrectionBanner({required this.note});

  final String note;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      margin: const EdgeInsets.only(bottom: 16),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: const Color(0xFFFFF4E5),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: const Color(0xFFFFCC80)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Icon(Icons.edit_note_rounded, color: Color(0xFFE65100)),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Please fix this and submit again',
                  style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800),
                ),
                const SizedBox(height: 4),
                Text(note, style: TextStyle(color: palette.textPrimary)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
