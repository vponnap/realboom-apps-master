import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../platform_config/domain/platform_config_option.dart';
import '../../../profile/presentation/widgets/platform_config_text_field.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_dropdown.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../profile/domain/profile_enums.dart';
import '../../domain/search_models.dart';

class SearchFilterSheet extends StatefulWidget {
  const SearchFilterSheet({super.key, required this.initial});

  final SearchFilters initial;

  @override
  State<SearchFilterSheet> createState() => _SearchFilterSheetState();
}

class _SearchFilterSheetState extends State<SearchFilterSheet> {
  late final _minAge = TextEditingController(
    text: widget.initial.minAge?.toString(),
  );
  late final _maxAge = TextEditingController(
    text: widget.initial.maxAge?.toString(),
  );
  late final _city = TextEditingController(text: widget.initial.city);
  late final _state = TextEditingController(text: widget.initial.state);
  late final _community = TextEditingController(text: widget.initial.community);
  late final _religion = TextEditingController(text: widget.initial.religion);
  Diet? _diet;
  FamilyType? _familyType;

  @override
  void initState() {
    super.initState();
    _diet = widget.initial.diet;
    _familyType = widget.initial.familyType;
  }

  @override
  void dispose() {
    for (final c in [_minAge, _maxAge, _city, _state, _community, _religion]) {
      c.dispose();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    Widget sectionLabel(IconData icon, String text) => Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Row(
        children: [
          Icon(icon, size: 16, color: palette.kumkum),
          const SizedBox(width: 6),
          Text(
            text.toUpperCase(),
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w700,
              letterSpacing: AppTypography.eyebrowLetterSpacing,
              color: palette.textMuted,
            ),
          ),
        ],
      ),
    );

    return DraggableScrollableSheet(
      initialChildSize: 0.8,
      maxChildSize: 0.95,
      expand: false,
      builder: (context, scrollController) {
        return Container(
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
          ),
          child: Column(
            children: [
              const SizedBox(height: 10),
              Container(
                width: 42,
                height: 4,
                decoration: BoxDecoration(
                  color: palette.border,
                  borderRadius: BorderRadius.circular(4),
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 14, 12, 4),
                child: Row(
                  children: [
                    Icon(
                      PhosphorIconsBold.slidersHorizontal,
                      color: palette.kumkum,
                      size: 20,
                    ),
                    const SizedBox(width: 8),
                    Text(
                      l10n.searchFiltersTitle,
                      style: Theme.of(context).textTheme.titleLarge,
                    ),
                    const Spacer(),
                    TextButton(
                      onPressed: () =>
                          Navigator.pop(context, const SearchFilters()),
                      child: Text(l10n.searchFiltersClearAll),
                    ),
                  ],
                ),
              ),
              Expanded(
                child: ListView(
                  controller: scrollController,
                  padding: const EdgeInsets.fromLTRB(20, 8, 20, 20),
                  children: [
                    sectionLabel(
                      PhosphorIconsBold.cake,
                      l10n.preferencesAgeRange,
                    ),
                    Row(
                      children: [
                        Expanded(
                          child: TextField(
                            controller: _minAge,
                            keyboardType: TextInputType.number,
                            decoration: InputDecoration(
                              labelText: l10n.preferencesMinAge,
                            ),
                          ),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: TextField(
                            controller: _maxAge,
                            keyboardType: TextInputType.number,
                            decoration: InputDecoration(
                              labelText: l10n.preferencesMaxAge,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 24),
                    sectionLabel(
                      PhosphorIconsBold.mapPin,
                      l10n.profileSectionLocation,
                    ),
                    PlatformConfigTextField(
                      controller: _state,
                      category: PlatformConfigCategory.state,
                      label: l10n.profileFieldState,
                    ),
                    const SizedBox(height: 12),
                    PlatformConfigTextField(
                      controller: _city,
                      category: PlatformConfigCategory.city,
                      label: l10n.profileFieldCity,
                      parentController: _state,
                    ),
                    const SizedBox(height: 24),
                    sectionLabel(
                      PhosphorIconsBold.flowerLotus,
                      l10n.searchFiltersCommunityFaith,
                    ),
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
                    const SizedBox(height: 24),
                    sectionLabel(
                      PhosphorIconsBold.tag,
                      l10n.searchFiltersLifestyle,
                    ),
                    AppDropdown<Diet>(
                      value: _diet,
                      items: Diet.values,
                      itemLabel: (v) => v.label(l10n),
                      labelText: l10n.profileFieldDiet,
                      hintText: l10n.searchFiltersAny,
                      canClearSelection: true,
                      onChanged: (v) => setState(() => _diet = v),
                    ),
                    const SizedBox(height: 12),
                    AppDropdown<FamilyType>(
                      value: _familyType,
                      items: FamilyType.values,
                      itemLabel: (v) => v.label(l10n),
                      labelText: l10n.profileFieldFamilyType,
                      hintText: l10n.searchFiltersAny,
                      canClearSelection: true,
                      onChanged: (v) => setState(() => _familyType = v),
                    ),
                    const SizedBox(height: 28),
                    PrimaryButton(
                      label: l10n.searchFiltersApply,
                      onPressed: () => Navigator.pop(
                        context,
                        SearchFilters(
                          minAge: int.tryParse(_minAge.text.trim()),
                          maxAge: int.tryParse(_maxAge.text.trim()),
                          city: _city.text.trim().isEmpty
                              ? null
                              : _city.text.trim(),
                          state: _state.text.trim().isEmpty
                              ? null
                              : _state.text.trim(),
                          community: _community.text.trim().isEmpty
                              ? null
                              : _community.text.trim(),
                          religion: _religion.text.trim().isEmpty
                              ? null
                              : _religion.text.trim(),
                          diet: _diet,
                          familyType: _familyType,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}
