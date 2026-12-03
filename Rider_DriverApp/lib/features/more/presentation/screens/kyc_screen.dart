import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../widgets/driver_detail_scaffold.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../auth/domain/auth_state.dart';
import '../../../auth/providers/auth_provider.dart';

class KycScreen extends ConsumerWidget {
  const KycScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final auth = ref.watch(authStateProvider);
    final driverId = auth.driverId;
    final palette = context.palette;
    if (driverId == null) {
      return const DriverDetailScaffold(
        title: 'KYC Details',
        subtitle: 'Driver and vehicle verification',
        icon: Icons.verified_user_outlined,
        fallbackRoute: '/profile',
        child: Center(child: Text('Not authenticated')),
      );
    }

    return DriverDetailScaffold(
      title: 'KYC Details',
      subtitle: 'Driver and vehicle verification',
      icon: Icons.verified_user_outlined,
      accent: palette.primary,
      fallbackRoute: '/profile',
      child: FutureBuilder<Map<String, dynamic>>(
        future: ref.read(authRepositoryProvider).fetchProfile(driverId),
        builder: (context, snapshot) {
          final profile = snapshot.data ?? {};
          final name = profile['name']?.toString().trim().isNotEmpty == true
              ? profile['name'].toString()
              : (auth.user?.name ?? 'Driver');
          final mobile = profile['mobile']?.toString() ?? auth.phone ?? '-';
          final email = profile['email']?.toString();
          final vehicleNumber = profile['vehicleNumber']?.toString();
          final vehicleType = profile['vehicleType']?.toString();
          final vehicleModel = profile['vehicleModel']?.toString();
          final status = profile['status']?.toString() ?? 'inactive';
          final initials = name.trim().split(' ')
              .where((s) => s.isNotEmpty)
              .take(2)
              .map((s) => s[0].toUpperCase())
              .join();

          if (snapshot.connectionState != ConnectionState.done && snapshot.data == null) {
            return const AppScrollView(
              padding: EdgeInsets.zero,
              children: [
                SkeletonCard(height: 140, showLeading: true),
                SizedBox(height: 20),
                SkeletonCard(height: 120),
              ],
            );
          }

          return AppScrollView(
            padding: DriverDetailScaffold.listPadding(context),
            children: [
              Center(
                child: Column(
                  children: [
                    CircleAvatar(
                      radius: 44,
                      backgroundColor: palette.primarySoft,
                      child: Text(
                        initials.isNotEmpty ? initials : 'DR',
                        style: TextStyle(
                          fontSize: 28,
                          fontWeight: FontWeight.w900,
                          color: palette.primary,
                        ),
                      ),
                    ),
                    const SizedBox(height: 10),
                    Text(
                      name,
                      style: TextStyle(
                        color: palette.textPrimary,
                        fontSize: 22,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    Text(
                      'ID: $driverId',
                      style: TextStyle(color: palette.textMuted, fontSize: 11),
                    ),
                    const SizedBox(height: 8),
                    StatusPill(
                      status == 'active' ? AppStatus.active : AppStatus.inactive,
                      label: status == 'active' ? 'Active Driver' : 'Inactive',
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 20),
              Text(
                'Personal Details',
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 16,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 10),
              AppCard(
                child: Column(
                  children: [
                    _DetailRow(icon: Icons.person_outline, label: 'Full Name', value: name),
                    const Divider(height: 20),
                    _DetailRow(icon: Icons.phone_outlined, label: 'Mobile', value: mobile),
                    if (email != null && email.isNotEmpty) ...[
                      const Divider(height: 20),
                      _DetailRow(icon: Icons.email_outlined, label: 'Email', value: email),
                    ],
                  ],
                ),
              ),
              const SizedBox(height: 16),
              Text(
                'Vehicle Information',
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 16,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 10),
              AppCard(
                child: Column(
                  children: [
                    _DetailRow(
                      icon: Icons.directions_car_outlined,
                      label: 'Vehicle Number',
                      value: vehicleNumber ?? 'Not assigned',
                    ),
                    const Divider(height: 20),
                    _DetailRow(
                      icon: Icons.category_outlined,
                      label: 'Vehicle Type',
                      value: vehicleType ?? 'Not specified',
                    ),
                    if (vehicleModel != null && vehicleModel.isNotEmpty) ...[
                      const Divider(height: 20),
                      _DetailRow(
                        icon: Icons.commute_outlined,
                        label: 'Vehicle Model',
                        value: vehicleModel,
                      ),
                    ],
                  ],
                ),
              ),
              const SizedBox(height: 16),
              AppCard(
                color: palette.primarySoft,
                child: Row(
                  children: [
                    Icon(Icons.verified_user_outlined, color: palette.primary),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'KYC Verification',
                            style: TextStyle(
                              fontWeight: FontWeight.w800,
                              color: palette.primaryDark,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            'For changes contact admin support.',
                            style: TextStyle(
                              color: palette.textSecondary,
                              fontSize: 12,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Builder(builder: (context) {
                      final kycStatus = auth.onboardingStatus;
                      final approved = kycStatus == DriverOnboardingStatus.active;
                      final rejected = auth.isOnboardingRejected;
                      return StatusPill(
                        approved
                            ? AppStatus.verified
                            : rejected
                                ? AppStatus.rejected
                                : AppStatus.pending,
                      );
                    }),
                  ],
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}

class _DetailRow extends StatelessWidget {
  const _DetailRow({required this.icon, required this.label, required this.value});

  final IconData icon;
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: [
        Icon(icon, size: 20, color: palette.textSecondary),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                label,
                style: TextStyle(color: palette.textMuted, fontSize: 11),
              ),
              const SizedBox(height: 2),
              Text(
                value,
                style: TextStyle(
                  color: palette.textPrimary,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
