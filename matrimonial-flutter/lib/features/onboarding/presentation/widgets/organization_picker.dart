import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/signup_organization.dart';

/// Required choice of the organization an applicant joins, shown only when
/// more than one organization is open for self-signup. Reports the public
/// organization code; nothing internal is shown or returned.
class OrganizationPicker extends StatefulWidget {
  const OrganizationPicker({
    super.key,
    required this.organizations,
    required this.onContinue,
    this.errorMessage,
  });

  final List<SignupOrganization> organizations;
  final ValueChanged<SignupOrganization> onContinue;

  /// Shown above the list, e.g. when the server said a choice is required.
  final String? errorMessage;

  @override
  State<OrganizationPicker> createState() => _OrganizationPickerState();
}

class _OrganizationPickerState extends State<OrganizationPicker> {
  SignupOrganization? _selected;
  bool _showRequired = false;

  void _continue() {
    final selected = _selected;
    if (selected == null) {
      setState(() => _showRequired = true);
      return;
    }
    widget.onContinue(selected);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final palette = context.palette;
    final error = _showRequired
        ? l10n.registerOrgRequired
        : widget.errorMessage;
    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(title: Text(l10n.registerOrgTitle)),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(20),
          children: [
            Text(
              l10n.registerOrgMessage,
              style: Theme.of(context).textTheme.bodyMedium
                  ?.copyWith(color: palette.textSecondary),
            ),
            if (error != null) ...[
              const SizedBox(height: 12),
              Text(
                error,
                key: const Key('organization-error'),
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            ],
            const SizedBox(height: 12),
            for (final org in widget.organizations)
              ListTile(
                key: Key('organization-${org.code}'),
                title: Text(org.name),
                selected: _selected == org,
                trailing: _selected == org
                    ? Icon(PhosphorIconsBold.checkCircle, color: palette.kumkum)
                    : null,
                onTap: () => setState(() {
                  _selected = org;
                  _showRequired = false;
                }),
              ),
            const SizedBox(height: 20),
            PrimaryButton(
              label: l10n.registerOrgContinue,
              onPressed: _continue,
            ),
          ],
        ),
      ),
    );
  }
}
