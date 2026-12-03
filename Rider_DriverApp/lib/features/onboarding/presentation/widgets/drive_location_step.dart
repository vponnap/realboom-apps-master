import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../data/drive_location_models.dart';
import '../../data/onboarding_repository.dart';
import '../../data/signup_organization_repository.dart';
import '../drive_location_strings.dart';

/// "Where will you drive?": asked once, before a driver's onboarding submission is created.
///
/// Organization: none offered skips the question, one is chosen silently, several make the driver
/// pick one. Then the franchises of that organization are grouped by city; the driver picks a city
/// and one of its franchises, or company-run (no franchise). Company-run always stays possible, also
/// when the franchises fail to load or there are none.
class DriveLocationStep extends ConsumerStatefulWidget {
  const DriveLocationStep({
    super.key,
    required this.onboardingType,
    required this.onConfirmed,
    required this.onBack,
  });

  final String onboardingType;
  final ValueChanged<DriveLocationChoice> onConfirmed;
  final VoidCallback onBack;

  @override
  ConsumerState<DriveLocationStep> createState() => _DriveLocationStepState();
}

class _DriveLocationStepState extends ConsumerState<DriveLocationStep> {
  bool _orgsLoading = true;
  String? _orgsError;
  List<SignupOrganization> _orgs = const [];
  String? _orgCode;

  bool _franchisesLoading = false;
  String? _franchisesError;
  List<FranchiseCity> _cities = const [];
  String? _cityId;
  String? _franchiseId;
  bool _companyRun = false;

  /// Bumped on every franchise load, so an answer for an organization no longer selected is ignored.
  int _franchiseRequest = 0;
  bool _showErrors = false;

  @override
  void initState() {
    super.initState();
    _loadOrganizations();
  }

  bool get _mustPickOrganization => _orgs.length > 1;

  Future<void> _loadOrganizations() async {
    setState(() {
      _orgsLoading = true;
      _orgsError = null;
    });
    try {
      final orgs = await ref.read(signupOrganizationRepositoryProvider).list();
      if (!mounted) return;
      setState(() {
        _orgs = orgs;
        _orgsLoading = false;
        _orgCode = orgs.length == 1 ? orgs.single.code : null;
      });
      if (!_mustPickOrganization) _loadFranchises();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _orgsLoading = false;
        _orgsError = _readable(e);
      });
    }
  }

  void _selectOrganization(String? code) {
    if (code == null || code == _orgCode) return;
    setState(() => _orgCode = code);
    _loadFranchises();
  }

  Future<void> _loadFranchises() async {
    final request = ++_franchiseRequest;
    setState(() {
      _franchisesLoading = true;
      _franchisesError = null;
      _cities = const [];
      _cityId = null;
      _franchiseId = null;
      _companyRun = false;
    });
    try {
      final options = await ref.read(onboardingRepositoryProvider).getFranchiseOptions(
            type: widget.onboardingType,
            organizationCode: _orgCode,
          );
      if (!mounted || request != _franchiseRequest) return;
      final cities = FranchiseCity.group(options);
      setState(() {
        _franchisesLoading = false;
        _cities = cities;
        _cityId = cities.length == 1 ? cities.single.cityId : null;
        // Nothing to choose from: company-run is the only answer.
        _companyRun = cities.isEmpty;
      });
    } catch (e) {
      if (!mounted || request != _franchiseRequest) return;
      setState(() {
        _franchisesLoading = false;
        _franchisesError = _readable(e);
        _companyRun = true;
      });
    }
  }

  void _selectCity(String? cityId) {
    if (cityId == null || cityId == _cityId) return;
    setState(() {
      _cityId = cityId;
      _franchiseId = null;
    });
  }

  void _selectFranchise(String franchiseId) => setState(() {
        _franchiseId = franchiseId;
        _companyRun = false;
      });

  void _selectCompanyRun() => setState(() {
        _franchiseId = null;
        _companyRun = true;
      });

  bool get _organizationAnswered => !_mustPickOrganization || _orgCode != null;
  bool get _franchiseAnswered => _companyRun || _franchiseId != null;

  void _continue() {
    if (!_organizationAnswered || !_franchiseAnswered) {
      setState(() => _showErrors = true);
      return;
    }
    String? cityName;
    for (final c in _cities) {
      if (c.cityId == _cityId) cityName = c.cityName;
    }
    widget.onConfirmed(DriveLocationChoice(
      organizationCode: _orgCode,
      franchiseId: _companyRun ? null : _franchiseId,
      cityName: cityName,
    ));
  }

  static String _readable(Object error) => error.toString().replaceFirst('Exception: ', '');

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text(DriveLocationStrings.title),
        leading: IconButton(
          icon: const Icon(Icons.arrow_back_rounded),
          tooltip: DriveLocationStrings.back,
          onPressed: widget.onBack,
        ),
      ),
      body: _orgsLoading
          ? const Center(child: CircularProgressIndicator())
          : _orgsError != null
              ? _ErrorPanel(
                  message: '${DriveLocationStrings.organizationsFailed} $_orgsError',
                  onRetry: _loadOrganizations,
                )
              : Column(
                  children: [
                    Expanded(
                      child: ListView(
                        padding: const EdgeInsets.fromLTRB(20, 8, 20, 24),
                        children: [
                          Text(DriveLocationStrings.intro, style: TextStyle(color: palette.textSecondary)),
                          const SizedBox(height: 20),
                          if (_mustPickOrganization) ...[
                            DropdownButtonFormField<String>(
                              initialValue: _orgCode,
                              isExpanded: true,
                              decoration: InputDecoration(
                                labelText: DriveLocationStrings.organizationLabel,
                                errorText: _showErrors && _orgCode == null
                                    ? DriveLocationStrings.organizationRequired
                                    : null,
                              ),
                              items: [
                                for (final org in _orgs) DropdownMenuItem(value: org.code, child: Text(org.name)),
                              ],
                              onChanged: _selectOrganization,
                            ),
                            const SizedBox(height: 20),
                          ],
                          if (_organizationAnswered) ..._franchiseSection(palette),
                        ],
                      ),
                    ),
                    Padding(
                      padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
                      child: PrimaryButton(
                        label: DriveLocationStrings.continueLabel,
                        onPressed: _franchisesLoading ? null : _continue,
                      ),
                    ),
                  ],
                ),
    );
  }

  List<Widget> _franchiseSection(AppPalette palette) {
    if (_franchisesLoading) {
      return const [Center(child: Padding(padding: EdgeInsets.all(16), child: CircularProgressIndicator()))];
    }
    FranchiseCity? city;
    for (final c in _cities) {
      if (c.cityId == _cityId) city = c;
    }
    return [
      if (_franchisesError != null) ...[
        Text(
          '${DriveLocationStrings.franchisesFailed} $_franchisesError',
          style: TextStyle(color: palette.error, fontWeight: FontWeight.w600),
        ),
        Align(
          alignment: Alignment.centerLeft,
          child: TextButton.icon(
            onPressed: _loadFranchises,
            icon: const Icon(Icons.refresh_rounded),
            label: const Text(DriveLocationStrings.retry),
          ),
        ),
        const SizedBox(height: 8),
      ] else if (_cities.isEmpty) ...[
        Text(DriveLocationStrings.noFranchises, style: TextStyle(color: palette.textSecondary)),
        const SizedBox(height: 12),
      ] else ...[
        DropdownButtonFormField<String>(
          key: ValueKey('city/$_orgCode'),
          initialValue: _cityId,
          isExpanded: true,
          decoration: const InputDecoration(labelText: DriveLocationStrings.cityLabel),
          items: [
            for (final c in _cities) DropdownMenuItem(value: c.cityId, child: Text(c.cityName)),
          ],
          onChanged: _selectCity,
        ),
        const SizedBox(height: 16),
      ],
      Text(
        DriveLocationStrings.franchiseHeading,
        style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800),
      ),
      const SizedBox(height: 4),
      if (city != null)
        for (final franchise in city.franchises)
          _ChoiceTile(
            title: franchise.name,
            selected: !_companyRun && _franchiseId == franchise.franchiseId,
            onTap: () => _selectFranchise(franchise.franchiseId),
          ),
      _ChoiceTile(
        title: DriveLocationStrings.companyRun,
        subtitle: DriveLocationStrings.companyRunHint,
        selected: _companyRun,
        onTap: _selectCompanyRun,
      ),
      if (_showErrors && !_franchiseAnswered)
        Padding(
          padding: const EdgeInsets.only(top: 4),
          child: Text(DriveLocationStrings.chooseFranchise, style: TextStyle(color: palette.error)),
        ),
    ];
  }
}

/// One single-choice row (a radio look without the deprecated Radio group API).
class _ChoiceTile extends StatelessWidget {
  const _ChoiceTile({required this.title, required this.selected, required this.onTap, this.subtitle});

  final String title;
  final String? subtitle;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: Colors.transparent,
      child: ListTile(
        contentPadding: EdgeInsets.zero,
        onTap: onTap,
        selected: selected,
        leading: Icon(
          selected ? Icons.radio_button_checked_rounded : Icons.radio_button_unchecked_rounded,
          color: selected ? palette.primary : palette.textSecondary,
        ),
        title: Text(title, style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w600)),
        subtitle: subtitle == null ? null : Text(subtitle!, style: TextStyle(color: palette.textSecondary)),
      ),
    );
  }
}

class _ErrorPanel extends StatelessWidget {
  const _ErrorPanel({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(Icons.error_outline_rounded, color: palette.error, size: 48),
            const SizedBox(height: 16),
            Text(
              message,
              textAlign: TextAlign.center,
              style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 20),
            PrimaryButton(label: DriveLocationStrings.retry, onPressed: onRetry),
          ],
        ),
      ),
    );
  }
}
