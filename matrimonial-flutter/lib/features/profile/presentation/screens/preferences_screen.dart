import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../platform_config/domain/platform_config_option.dart';
import '../../../../core/money/money.dart';
import '../../../../core/money/money_constants.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/profile.dart';
import '../../domain/profile_enums.dart';
import '../../providers/preference_provider.dart';
import '../widgets/tag_input_field.dart';

/// Sets the criteria `GET /api/profiles/matches` (Home's "Suggested for
/// you") scores candidates against — without this, matching has nothing
/// to weight beyond age defaults.
class PreferencesScreen extends ConsumerWidget {
  const PreferencesScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final preferenceAsync = ref.watch(preferenceControllerProvider);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.settingsPartnerPreferences,
        showBackButton: true,
      ),
      body: preferenceAsync.when(
        loading: () => const AppLoading(),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(preferenceControllerProvider),
        ),
        data: (preference) => _PreferenceForm(initial: preference.input),
      ),
    );
  }
}

class _PreferenceForm extends ConsumerStatefulWidget {
  const _PreferenceForm({required this.initial});

  final PreferenceInput initial;

  @override
  ConsumerState<_PreferenceForm> createState() => _PreferenceFormState();
}

class _PreferenceFormState extends ConsumerState<_PreferenceForm> {
  late final _minAge = TextEditingController(
    text: widget.initial.minAge.toString(),
  );
  late final _maxAge = TextEditingController(
    text: widget.initial.maxAge.toString(),
  );
  late final _minHeight = TextEditingController(
    text: widget.initial.minHeightCm?.toString() ?? '',
  );
  late final _maxHeight = TextEditingController(
    text: widget.initial.maxHeightCm?.toString() ?? '',
  );
  late final _minIncome = TextEditingController(
    text: widget.initial.minAnnualIncome?.value.round().toString() ?? '',
  );
  late final _maxIncome = TextEditingController(
    text: widget.initial.maxAnnualIncome?.value.round().toString() ?? '',
  );

  /// Currency the income range is kept in (the saved one, else the default).
  String get _incomeCurrency =>
      widget.initial.minAnnualIncome?.code ??
      widget.initial.maxAnnualIncome?.code ??
      MoneyConstants.defaultCurrency;
  late List<String> _communities = widget.initial.preferredCommunities;
  late List<String> _locations = widget.initial.preferredLocations;
  late List<String> _education = widget.initial.preferredEducation;
  late List<String> _professions = widget.initial.preferredProfessions;
  late final Set<Diet> _diets = widget.initial.preferredDiets.toSet();
  late final Set<MaritalStatus> _maritalStatuses = widget
      .initial
      .preferredMaritalStatuses
      .toSet();

  @override
  void dispose() {
    _minAge.dispose();
    _maxAge.dispose();
    _minHeight.dispose();
    _maxHeight.dispose();
    _minIncome.dispose();
    _maxIncome.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    final l10n = AppLocalizations.of(context);
    final minAge = int.tryParse(_minAge.text.trim());
    final maxAge = int.tryParse(_maxAge.text.trim());
    if (minAge == null || maxAge == null) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(l10n.preferencesInvalidAgeRange)));
      return;
    }
    if (minAge < 18 || maxAge < minAge) {
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(l10n.preferencesAgeRangeCheck)));
      return;
    }
    await ref
        .read(preferenceControllerProvider.notifier)
        .updatePreference(
          PreferenceInput(
            minAge: minAge,
            maxAge: maxAge,
            preferredCommunities: _communities,
            preferredLocations: _locations,
            preferredEducation: _education,
            preferredProfessions: _professions,
            preferredDiets: _diets.toList(),
            minHeightCm: int.tryParse(_minHeight.text.trim()),
            maxHeightCm: int.tryParse(_maxHeight.text.trim()),
            preferredMaritalStatuses: _maritalStatuses.toList(),
            minAnnualIncome: Money.fromJson(
              int.tryParse(_minIncome.text.trim()),
              defaultCode: _incomeCurrency,
            ),
            maxAnnualIncome: Money.fromJson(
              int.tryParse(_maxIncome.text.trim()),
              defaultCode: _incomeCurrency,
            ),
          ),
        );
    if (!mounted) return;
    final result = ref.read(preferenceControllerProvider);
    if (result.hasError) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(friendlyErrorMessage(result.error!))),
      );
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(AppLocalizations.of(context).preferencesSaved)),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final saving = ref.watch(preferenceControllerProvider).isLoading;

    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        Text(
          l10n.preferencesAgeRange,
          style: Theme.of(context).textTheme.titleSmall,
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(
              child: TextField(
                controller: _minAge,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(labelText: l10n.preferencesMinAge),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: TextField(
                controller: _maxAge,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(labelText: l10n.preferencesMaxAge),
              ),
            ),
          ],
        ),
        const SizedBox(height: 24),
        Text(
          l10n.preferencesHeightRange,
          style: Theme.of(context).textTheme.titleSmall,
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(
              child: TextField(
                controller: _minHeight,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(
                  labelText: l10n.preferencesMinHeight,
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: TextField(
                controller: _maxHeight,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(
                  labelText: l10n.preferencesMaxHeight,
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 24),
        Text(
          l10n.preferencesIncomeRange,
          style: Theme.of(context).textTheme.titleSmall,
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(
              child: TextField(
                controller: _minIncome,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(
                  labelText: l10n.preferencesMinIncome,
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: TextField(
                controller: _maxIncome,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(
                  labelText: l10n.preferencesMaxIncome,
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 24),
        Text(
          l10n.preferencesMaritalStatusOptional,
          style: Theme.of(context).textTheme.titleSmall,
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final status in MaritalStatus.values)
              FilterChip(
                label: Text(status.label(l10n)),
                selected: _maritalStatuses.contains(status),
                onSelected: (selected) => setState(() {
                  if (selected) {
                    _maritalStatuses.add(status);
                  } else {
                    _maritalStatuses.remove(status);
                  }
                }),
              ),
          ],
        ),
        const SizedBox(height: 24),
        Text(
          l10n.preferencesDietOptional,
          style: Theme.of(context).textTheme.titleSmall,
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final diet in Diet.values)
              FilterChip(
                label: Text(diet.label(l10n)),
                selected: _diets.contains(diet),
                onSelected: (selected) => setState(() {
                  if (selected) {
                    _diets.add(diet);
                  } else {
                    _diets.remove(diet);
                  }
                }),
              ),
          ],
        ),
        const SizedBox(height: 24),
        TagInputField(
          label: l10n.preferencesCommunities,
          categories: const [PlatformConfigCategory.community],
          values: _communities,
          onChanged: (v) => setState(() => _communities = v),
        ),
        const SizedBox(height: 20),
        TagInputField(
          label: l10n.preferencesLocations,
          categories: const [
            PlatformConfigCategory.state,
            PlatformConfigCategory.city,
          ],
          values: _locations,
          onChanged: (v) => setState(() => _locations = v),
        ),
        const SizedBox(height: 20),
        TagInputField(
          label: l10n.preferencesEducation,
          categories: const [PlatformConfigCategory.education],
          values: _education,
          onChanged: (v) => setState(() => _education = v),
        ),
        const SizedBox(height: 20),
        TagInputField(
          label: l10n.preferencesProfessions,
          categories: const [PlatformConfigCategory.profession],
          values: _professions,
          onChanged: (v) => setState(() => _professions = v),
        ),
        const SizedBox(height: 28),
        PrimaryButton(
          label: l10n.preferencesSaveButton,
          loading: saving,
          onPressed: _save,
        ),
        const SizedBox(height: 20),
      ],
    );
  }
}
