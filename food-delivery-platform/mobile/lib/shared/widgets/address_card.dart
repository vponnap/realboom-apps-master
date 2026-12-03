import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_radius.dart';

/// Selectable/plain address row used on Addresses and Checkout screens.
/// Accepts the raw address map returned by the API so no model changes
/// are required.
class AddressCard extends StatelessWidget {
  const AddressCard({
    required this.address,
    this.onTap,
    this.selectable = false,
    this.selected = false,
    this.trailing,
    super.key,
  });

  final Map<String, dynamic> address;
  final VoidCallback? onTap;
  final bool selectable;
  final bool selected;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final isDefault = address['isDefault'] == true;
    final title = '${address['houseNumber'] ?? ''}, ${address['area'] ?? ''}';
    final subtitleParts = [
      if ((address['street'] ?? '').toString().isNotEmpty) address['street'],
      '${address['city'] ?? ''} ${address['postalCode'] ?? ''}'.trim(),
    ].whereType<String>().where((s) => s.isNotEmpty).join('\n');

    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: AppRadius.lgAll,
        border: Border.all(
          color: selectable && selected ? AppColors.primary : AppColors.border,
          width: selectable && selected ? 1.6 : 1,
        ),
      ),
      child: InkWell(
        onTap: onTap,
        borderRadius: AppRadius.lgAll,
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (selectable)
                Icon(
                  selected
                      ? Icons.radio_button_checked_rounded
                      : Icons.radio_button_off_rounded,
                  color: selected ? AppColors.primary : AppColors.textMuted,
                )
              else
                Container(
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: AppColors.primaryLight,
                    borderRadius: AppRadius.mdAll,
                  ),
                  child: Icon(
                    isDefault ? Icons.home_rounded : Icons.location_on_outlined,
                    color: AppColors.primary,
                  ),
                ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: const TextStyle(fontWeight: FontWeight.w700),
                    ),
                    if (subtitleParts.isNotEmpty) ...[
                      const SizedBox(height: 4),
                      Text(
                        subtitleParts,
                        style: const TextStyle(
                          color: AppColors.textSecondary,
                          fontSize: 12.5,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
              if (trailing != null)
                trailing!
              else if (isDefault)
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 4,
                  ),
                  decoration: BoxDecoration(
                    color: AppColors.primaryLight,
                    borderRadius: AppRadius.smAll,
                  ),
                  child: const Text(
                    'Default',
                    style: TextStyle(
                      fontSize: 11,
                      fontWeight: FontWeight.w700,
                      color: AppColors.primaryDark,
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
