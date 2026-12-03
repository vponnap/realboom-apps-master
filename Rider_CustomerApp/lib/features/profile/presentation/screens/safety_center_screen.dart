import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../../core/platform/external_actions.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../cab_booking/cab_booking_constants.dart';
import '../../../cab_booking/presentation/trip_share_actions.dart';
import '../../../cab_booking/providers/booking_flow_provider.dart';
import '../../../cab_booking/providers/trip_share_provider.dart';
import '../../../support/domain/support_models.dart';
import '../../../support/presentation/support_contact_helpers.dart';
import '../../../support/support_constants.dart';

class SafetyCenterScreen extends ConsumerStatefulWidget {
  const SafetyCenterScreen({super.key});

  @override
  ConsumerState<SafetyCenterScreen> createState() => _SafetyCenterScreenState();
}

class _SafetyCenterScreenState extends ConsumerState<SafetyCenterScreen> {
  String emergencyName = '';
  String emergencyPhone = '';

  @override
  void initState() {
    super.initState();
    Future.microtask(_loadEmergencyContact);
  }

  Future<void> _loadEmergencyContact() async {
    final userId = await ref.read(secureStorageProvider).getUserId();
    if (userId == null || userId.isEmpty) return;
    try {
      final profile =
          await ref.read(authRepositoryProvider).getUserProfile(userId);
      if (!mounted) return;
      setState(() {
        emergencyName = profile['emergencyContactName']?.toString() ?? '';
        emergencyPhone = profile['emergencyContactPhone']?.toString() ?? '';
      });
    } catch (_) {
      // Trusted Contacts remains available when profile loading fails.
    }
  }

  Future<void> _callEmergency() async {
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: 'Call emergency services?',
      message: 'Use this only for an immediate safety emergency. '
          'Your phone will dial 112.',
      confirmLabel: 'Call 112',
      icon: Icons.sos_rounded,
      confirmIcon: Icons.phone_rounded,
      tone: AppConfirmationTone.danger,
      barrierDismissible: false,
    );
    if (!confirmed) return;
    await _launch(Uri.parse('tel:112'));
  }

  Future<void> _launch(Uri uri) =>
      openExternalOrNotify(context, ref, uri, failureMessage: 'Unable to open this action');

  /// Shares a live tracking link of the active ride (7.4), or says why it cannot.
  Future<void> _shareTrip() async {
    final ride = ref.read(bookingFlowProvider);
    if (ride.rideId == null || ride.rideId!.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: const Text(TripShareStrings.noActiveTrip),
          action: SnackBarAction(
            label: TripShareStrings.viewTrips,
            onPressed: () => context.push('/my-trips'),
          ),
        ),
      );
      return;
    }
    await shareLiveTrip(context, ref);
  }

  Future<void> _showDriverVerification() async {
    final assignment = ref.read(bookingFlowProvider).driverAssignment;
    if (assignment == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: const Text('No driver is assigned to an active ride'),
          action: SnackBarAction(
            label: 'My trips',
            onPressed: () => context.push('/my-trips'),
          ),
        ),
      );
      return;
    }
    await showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder: (sheetContext) {
        final palette = sheetContext.palette;
        return SafeArea(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(22, 8, 22, 24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Container(
                      width: 48,
                      height: 48,
                      decoration: BoxDecoration(
                        color: palette.secondary.withValues(alpha: 0.11),
                        borderRadius: BorderRadius.circular(15),
                      ),
                      child: Icon(
                        Icons.verified_user_rounded,
                        color: palette.secondary,
                      ),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Driver verified',
                            style: TextStyle(
                              color: palette.textPrimary,
                              fontSize: 18,
                              fontWeight: FontWeight.w900,
                            ),
                          ),
                          Text(
                            'Match these details before boarding',
                            style: TextStyle(
                              color: palette.textMuted,
                              fontSize: 12,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 20),
                _VerificationRow(
                  label: 'Driver',
                  value: assignment.driverName ?? 'Assigned driver',
                ),
                _VerificationRow(
                  label: 'Vehicle',
                  value: assignment.vehicleNumber ?? 'Not available',
                ),
                _VerificationRow(
                  label: 'OTP',
                  value: ref.read(bookingFlowProvider).rideId ?? 'Available in trip',
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final hasContact = emergencyPhone.trim().isNotEmpty;
    final ride = ref.watch(bookingFlowProvider);
    final hasActiveRide = ride.rideId != null && ride.rideId!.isNotEmpty;
    final canShare = hasActiveRide && RideStatuses.shareable.contains(ride.rideStatus);
    final sharing = canShare && ref.watch(tripShareProvider).isSharing(ride.rideId);
    final supportPhone = watchSupportContactActions(ref)
        .where((a) => a.kind == SupportContactKind.phone)
        .firstOrNull;

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Safety Center',
            subtitle: 'Protection and support throughout your trip',
          ),
          Expanded(
            child: AppContentSurface(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(20, 22, 20, 36),
                children: [
                  Container(
                    padding: const EdgeInsets.all(22),
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        colors: [palette.primaryDark, palette.primary],
                        begin: Alignment.topLeft,
                        end: Alignment.bottomRight,
                      ),
                      borderRadius: BorderRadius.circular(24),
                    ),
                    child: Row(
                      children: [
                        Container(
                          width: 62,
                          height: 62,
                          decoration: BoxDecoration(
                            color:
                                palette.textOnPrimary.withValues(alpha: 0.14),
                            borderRadius: BorderRadius.circular(19),
                          ),
                          child: Icon(
                            Icons.health_and_safety_rounded,
                            color: palette.accent,
                            size: 34,
                          ),
                        ),
                        const SizedBox(width: 16),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                'Your safety matters',
                                style: TextStyle(
                                  color: palette.textOnPrimary,
                                  fontSize: 19,
                                  fontWeight: FontWeight.w900,
                                ),
                              ),
                              const SizedBox(height: 5),
                              Text(
                                hasActiveRide
                                    ? 'An active rider trip is ready for safety sharing.'
                                    : 'Prepare trusted contacts before your next journey.',
                                style: TextStyle(
                                  color: palette.textOnPrimary
                                      .withValues(alpha: 0.76),
                                  fontSize: 12,
                                  height: 1.4,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 18),
                  Material(
                    color: palette.error.withValues(alpha: 0.07),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(20),
                      side: BorderSide(
                        color: palette.error.withValues(alpha: 0.22),
                      ),
                    ),
                    child: InkWell(
                      onTap: _callEmergency,
                      borderRadius: BorderRadius.circular(20),
                      child: Padding(
                        padding: const EdgeInsets.all(18),
                        child: Row(
                          children: [
                            Container(
                              width: 52,
                              height: 52,
                              decoration: BoxDecoration(
                                color: palette.error,
                                borderRadius: BorderRadius.circular(17),
                              ),
                              child: const Icon(
                                Icons.sos_rounded,
                                color: AppColors.white,
                              ),
                            ),
                            const SizedBox(width: 14),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    'Emergency SOS',
                                    style: TextStyle(
                                      color: palette.textPrimary,
                                      fontSize: 16,
                                      fontWeight: FontWeight.w900,
                                    ),
                                  ),
                                  const SizedBox(height: 3),
                                  Text(
                                    'Call national emergency services (112)',
                                    style: TextStyle(
                                      color: palette.textSecondary,
                                      fontSize: 12,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            Icon(
                              Icons.phone_in_talk_rounded,
                              color: palette.error,
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(height: 24),
                  const _SectionTitle(
                    title: 'Trip protection',
                    subtitle: 'Tools available before and during your ride',
                  ),
                  const SizedBox(height: 12),
                  _SafetyGrid(
                    children: [
                      _SafetyAction(
                        icon: Icons.share_location_rounded,
                        title: TripShareStrings.share,
                        subtitle: sharing
                            ? TripShareStrings.safetySubtitleSharing
                            : canShare
                                ? TripShareStrings.safetySubtitleActive
                                : TripShareStrings.safetySubtitleIdle,
                        color: palette.primary,
                        onTap: _shareTrip,
                      ),
                      _SafetyAction(
                        icon: Icons.verified_user_rounded,
                        title: 'Verify driver',
                        subtitle: 'Match driver and vehicle',
                        color: palette.secondary,
                        onTap: _showDriverVerification,
                      ),
                      _SafetyAction(
                        icon: Icons.contact_phone_rounded,
                        title: 'Trusted contact',
                        subtitle: hasContact
                            ? '${emergencyName.isEmpty ? 'Contact' : emergencyName} configured'
                            : 'Add someone you trust',
                        color: palette.accent,
                        onTap: () => context.push('/trusted-contacts'),
                      ),
                      if (sharing)
                        _SafetyAction(
                          icon: Icons.location_disabled_rounded,
                          title: TripShareStrings.stop,
                          subtitle: TripShareStrings.safetySubtitleSharing,
                          color: palette.error,
                          onTap: () => stopLiveTripShare(context, ref),
                        ),
                      // The helpline comes from the organization's config; no button when none is set.
                      if (supportPhone != null)
                        _SafetyAction(
                          icon: Icons.support_agent_rounded,
                          title: SupportStrings.safetySupport,
                          subtitle: SupportStrings.safetySupportSubtitle,
                          color: palette.accentBlue,
                          onTap: () => openSupportContact(context, ref, supportPhone),
                        ),
                    ],
                  ),
                  const SizedBox(height: 24),
                  const _SectionTitle(
                    title: 'Safety checklist',
                    subtitle: 'Quick checks for a safer journey',
                  ),
                  const SizedBox(height: 12),
                  _ChecklistCard(
                    items: const [
                      'Match the driver, vehicle number and ride OTP.',
                      'Share trip details with someone you trust.',
                      'Use in-app communication and avoid sharing passwords.',
                      'Call 112 immediately when there is an urgent threat.',
                    ],
                  ),
                  const SizedBox(height: 20),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton.icon(
                      onPressed: () => context.go('/support'),
                      icon: const Icon(Icons.help_outline_rounded),
                      label: const Text('View help and support'),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle({required this.title, required this.subtitle});
  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(
              color: context.palette.textPrimary,
              fontSize: 17,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 3),
          Text(
            subtitle,
            style: TextStyle(
              color: context.palette.textMuted,
              fontSize: 12,
            ),
          ),
        ],
      );
}

class _SafetyGrid extends StatelessWidget {
  const _SafetyGrid({required this.children});
  final List<Widget> children;

  @override
  Widget build(BuildContext context) => GridView.count(
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        crossAxisCount: 2,
        crossAxisSpacing: 12,
        mainAxisSpacing: 12,
        childAspectRatio: 1.2,
        children: children,
      );
}

class _SafetyAction extends StatelessWidget {
  const _SafetyAction({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.color,
    required this.onTap,
  });
  final IconData icon;
  final String title;
  final String subtitle;
  final Color color;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: palette.card,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(20),
        side: BorderSide(color: color.withValues(alpha: 0.18)),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(15),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Container(
                width: 42,
                height: 42,
                decoration: BoxDecoration(
                  color: color.withValues(alpha: 0.11),
                  borderRadius: BorderRadius.circular(13),
                ),
                child: Icon(icon, color: color, size: 22),
              ),
              const Spacer(),
              Text(
                title,
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 14,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 3),
              Text(
                subtitle,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: palette.textMuted,
                  fontSize: 11,
                  height: 1.25,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ChecklistCard extends StatelessWidget {
  const _ChecklistCard({required this.items});
  final List<String> items;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          for (final item in items)
            Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(
                    Icons.check_circle_rounded,
                    color: palette.secondary,
                    size: 20,
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      item,
                      style: TextStyle(
                        color: palette.textSecondary,
                        fontSize: 13,
                        height: 1.35,
                      ),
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

class _VerificationRow extends StatelessWidget {
  const _VerificationRow({required this.label, required this.value});
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(bottom: 12),
        child: Row(
          children: [
            SizedBox(
              width: 82,
              child: Text(
                label,
                style: TextStyle(color: context.palette.textMuted),
              ),
            ),
            Expanded(
              child: Text(
                value,
                style: TextStyle(
                  color: context.palette.textPrimary,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        ),
      );
}
