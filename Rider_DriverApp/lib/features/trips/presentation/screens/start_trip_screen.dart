import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:pinput/pinput.dart';

import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../data/device_location_service.dart';
import '../../domain/location_fix.dart';
import '../../domain/ride_action_error.dart';
import '../../domain/ride_request.dart';
import '../../domain/trip_action_constants.dart';
import '../trip_action_flow.dart';
import '../widgets/waiting_at_pickup_card.dart';

class StartTripScreen extends ConsumerStatefulWidget {
  const StartTripScreen({super.key, this.ride});

  final RideRequest? ride;

  @override
  ConsumerState<StartTripScreen> createState() => _StartTripScreenState();
}

class _StartTripScreenState extends ConsumerState<StartTripScreen> {
  final _otpController = TextEditingController();
  bool _loading = false;
  String? _error;

  @override
  void dispose() {
    _otpController.dispose();
    super.dispose();
  }

  Future<void> _verifyAndStart() async {
    final rideId = widget.ride?.rideId;
    final otp = _otpController.text.trim();
    if (rideId == null || otp.length != 4) {
      setState(() => _error = 'Enter the 4 digit passenger OTP.');
      return;
    }

    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      // The location fix is optional on start (section 7.1): send it when the GPS has one quickly.
      final fixResult = await ref
          .read(deviceLocationServiceProvider)
          .currentFix(timeLimit: TripActionConfig.startFixTimeout)
          .catchError((_) => const LocationFixResult.unavailable(LocationUnavailableReason.noSignal));
      final started = await ref.read(dashboardRepositoryProvider).verifyTripOtp(
            rideId: rideId,
            otp: otp,
            fix: fixResult.fix,
          );
      HapticFeedback.heavyImpact();
      if (mounted) context.push('/live-trip', extra: widget.ride?.copyWith(waitingCharge: started?.waitingCharge));
    } catch (error) {
      if (!mounted) return;
      HapticFeedback.vibrate();
      setState(() {
        _loading = false;
        _error = _startErrorMessage(error);
      });
    }
  }

  /// The server's own explanation when it gave one (wrong OTP, locked out, ride not ready), otherwise what kind of
  /// failure it was, so a permission, network or server problem is not reported as a wrong OTP.
  String _startErrorMessage(Object error) {
    if (error is DioException) {
      final rideError = RideActionError.from(error);
      if (rideError.code != null) return messageForRideError(rideError);
      final data = error.response?.data;
      final message = data is Map ? data['errorMsg']?.toString() : null;
      if (message != null && message.isNotEmpty) return message;
      final code = error.response?.statusCode;
      if (code != null) return 'Could not start the trip (error $code). Please try again.';
      return 'Could not reach the server. Check your connection and try again.';
    }
    return 'Could not start the trip. Please try again.';
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final ride = widget.ride;
    final pinTheme = PinTheme(
      width: 62,
      height: 62,
      textStyle: TextStyle(
        fontSize: 22,
        fontWeight: FontWeight.w800,
        color: palette.textPrimary,
      ),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: palette.border),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.04),
            blurRadius: 8,
            offset: const Offset(0, 2),
          ),
        ],
      ),
    );

    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text('Ride OTP'),
        backgroundColor: Colors.transparent,
        flexibleSpace: Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              colors: [palette.primaryDark, palette.primary],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
        ),
        foregroundColor: Colors.white,
        elevation: 0,
        scrolledUnderElevation: 0,
      ),
      body: AppScrollView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
        separator: const SizedBox(height: 14),
        children: [
          AppCard(
            color: palette.primarySoft.withValues(alpha: 0.76),
            child: Row(
              children: [
                Container(
                  width: 54,
                  height: 54,
                  decoration: BoxDecoration(
                    color: palette.primary,
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Icon(
                    Icons.password_rounded,
                    color: palette.textOnPrimary,
                    size: 28,
                  ),
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Passenger OTP Required',
                        style: Theme.of(context).textTheme.titleMedium,
                      ),
                      Text(
                        'Ask the customer for the 4 digit trip code before starting.',
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                              color: palette.textSecondary,
                            ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          // The driver waits here for the customer: show the free waiting time and the charge after it (F2).
          if ((ride?.rideId ?? '').isNotEmpty) WaitingAtPickupSection(rideId: ride!.rideId),
          AppCard(
            child: Row(
              children: [
                _RideFact(
                  label: 'Fare',
                  value: Money.formatOrZero(ride?.amount, decimalDigits: 0),
                  icon: Icons.payments_rounded,
                ),
                _RideFact(
                  label: 'Distance',
                  value: '${(ride?.distanceKm ?? 0).toStringAsFixed(1)} km',
                  icon: Icons.route_rounded,
                ),
                if (ride?.vehicleType != null)
                  _RideFact(
                    label: 'Vehicle',
                    value: ride!.vehicleType!,
                    icon: Icons.local_taxi_rounded,
                  ),
              ],
            ),
          ),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                _TripMiniRow(
                  icon: Icons.radio_button_checked,
                  color: palette.success,
                  label: 'Pickup',
                  text: ride?.pickup ?? 'Pickup location unavailable',
                ),
                const Divider(height: 24),
                _TripMiniRow(
                  icon: Icons.location_on_rounded,
                  color: palette.error,
                  label: 'Drop',
                  text: ride?.drop ?? 'Drop location unavailable',
                ),
              ],
            ),
          ),
          AppCard(
            padding: const EdgeInsets.fromLTRB(16, 18, 16, 18),
            child: Column(
              children: [
                Text(
                  'Enter Trip OTP',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: 6),
                Text(
                  'Use the code shown on the customer app.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: palette.textSecondary,
                      ),
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 18),
                Pinput(
                  controller: _otpController,
                  autofocus: true,
                  length: 4,
                  keyboardType: TextInputType.number,
                  autofillHints: const [AutofillHints.oneTimeCode],
                  defaultPinTheme: pinTheme,
                  focusedPinTheme: pinTheme.copyWith(
                    decoration: pinTheme.decoration!.copyWith(
                      border: Border.all(color: palette.secondary, width: 2),
                    ),
                  ),
                  submittedPinTheme: pinTheme.copyWith(
                    decoration: pinTheme.decoration!.copyWith(
                      color: palette.secondary.withValues(alpha: 0.08),
                      border: Border.all(color: palette.secondary),
                    ),
                  ),
                  errorPinTheme: pinTheme.copyWith(
                    decoration: pinTheme.decoration!.copyWith(
                      border: Border.all(color: palette.error, width: 1.5),
                    ),
                  ),
                  onCompleted: (_) => _verifyAndStart(),
                ),
                if (_error != null) ...[
                  const SizedBox(height: 12),
                  Container(
                    width: double.infinity,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 10,
                    ),
                    decoration: BoxDecoration(
                      color: palette.error.withValues(alpha: 0.08),
                      borderRadius: BorderRadius.circular(8),
                      border: Border.all(
                        color: palette.error.withValues(alpha: 0.20),
                      ),
                    ),
                    child: Row(
                      children: [
                        Icon(
                          Icons.error_outline_rounded,
                          color: palette.error,
                          size: 18,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            _error!,
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                                  color: palette.error,
                                  fontWeight: FontWeight.w800,
                                ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ],
            ),
          ),
          CommonPrimaryButton(
            label: _loading ? 'Verifying...' : 'Start Trip',
            onPressed: _loading ? null : _verifyAndStart,
            isLoading: _loading,
            icon: Icons.play_arrow_rounded,
          ),
        ],
      ),
    );
  }
}

class _RideFact extends StatelessWidget {
  const _RideFact({
    required this.label,
    required this.value,
    required this.icon,
  });

  final String label;
  final String value;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Expanded(
      child: Column(
        children: [
          Icon(icon, color: palette.primary, size: 20),
          const SizedBox(height: 6),
          Text(
            label,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: palette.textSecondary,
                ),
          ),
          const SizedBox(height: 2),
          Text(
            value,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.labelMedium,
          ),
        ],
      ),
    );
  }
}

class _TripMiniRow extends StatelessWidget {
  const _TripMiniRow({
    required this.icon,
    required this.color,
    required this.label,
    required this.text,
  });

  final IconData icon;
  final Color color;
  final String label;
  final String text;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, color: color, size: 22),
        const SizedBox(width: 10),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                label,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: context.palette.textSecondary,
                    ),
              ),
              Text(text, style: Theme.of(context).textTheme.titleSmall),
            ],
          ),
        ),
      ],
    );
  }
}
