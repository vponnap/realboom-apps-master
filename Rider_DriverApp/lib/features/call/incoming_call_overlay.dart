import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/constants/app_constants.dart';
import '../../core/notifications/call_sound_player.dart';
import '../../core/notifications/notification_service.dart';
import '../../core/router/app_router.dart';
import '../../core/theme/app_theme.dart';
import 'call_constants.dart';
import 'call_signal_api.dart';
import 'call_state.dart';
import 'call_service.dart';

class IncomingCallOverlay extends ConsumerStatefulWidget {
  const IncomingCallOverlay({super.key, required this.invite});

  final CallInvite invite;

  @override
  ConsumerState<IncomingCallOverlay> createState() => _IncomingCallOverlayState();
}

class _IncomingCallOverlayState extends ConsumerState<IncomingCallOverlay>
    with SingleTickerProviderStateMixin {
  late AnimationController _pulseController;
  late Animation<double> _pulse;

  @override
  void initState() {
    super.initState();
    _pulseController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 900),
    )..repeat(reverse: true);
    _pulse = Tween<double>(begin: 1.0, end: 1.12).animate(
      CurvedAnimation(parent: _pulseController, curve: Curves.easeInOut),
    );
    CallSoundPlayer.instance.play();
    // Dismiss the background/terminated-state notification now that the overlay is visible.
    NotificationService.cancelCallInviteNotification().ignore();
  }

  /// Accept or decline already chosen: a second tap does nothing (it used to
  /// start a second call and stack a second call screen).
  bool _answered = false;

  @override
  void dispose() {
    CallSoundPlayer.instance.stop();
    _pulseController.dispose();
    super.dispose();
  }

  Future<void> _accept() async {
    if (_answered) return;
    _answered = true;
    final rideId = widget.invite.rideId;

    // Capture all provider values before any suspend point — the overlay is
    // removed from the tree when callInviteProvider is set to null, which
    // disposes this widget. Any ref.read() after that point throws.
    final api = ref.read(callSignalApiProvider);
    final invite = ref.read(callInviteProvider.notifier);
    final navigatorKey = ref.read(appNavigatorKeyProvider);
    unawaited(CallSoundPlayer.instance.stop());

    final credentials = await api.credentials();
    // The caller gave up meanwhile (call_ended cleared the invite): nothing to join.
    if (invite.state?.rideId != rideId) return;
    // The overlay is an entry of MaterialApp.builder (not a route): clearing the
    // invite removes it, and nothing is popped from the ride's navigator.
    invite.state = null;
    if (credentials == null) return;

    try {
      await api.answer(rideId);
    } catch (_) {}

    try {
      await CallService.instance.startCall(
        rideId: rideId,
        userId: credentials.userId,
        token: credentials.token,
      );
    } catch (_) {
      return;
    }

    navigatorKey.currentState?.push(
      MaterialPageRoute(
        builder: (_) => CallScreenWrapper(rideId: rideId, isCallee: true),
        fullscreenDialog: true,
      ),
    );
  }

  Future<void> _decline() async {
    if (_answered) return;
    _answered = true;
    final api = ref.read(callSignalApiProvider);
    final invite = ref.read(callInviteProvider.notifier);
    unawaited(CallSoundPlayer.instance.stop());
    // Only the overlay goes away; the ride screen under it is not touched.
    invite.state = null;
    try {
      await api.decline(widget.invite.rideId);
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    final callerLabel = widget.invite.callerRole == ActorRoles.customer ? 'Customer' : 'Passenger';
    return Material(
      color: Colors.transparent,
      child: Container(
        color: AppColors.primaryDark.withValues(alpha: 0.92),
        child: SafeArea(
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              const SizedBox(height: 40),
              ScaleTransition(
                scale: _pulse,
                child: Container(
                  width: 96,
                  height: 96,
                  decoration: const BoxDecoration(
                    shape: BoxShape.circle,
                    color: Colors.white,
                  ),
                  child: ClipOval(
                    child: Image.asset(
                      'assets/images/ridericon.jpg',
                      width: 96,
                      height: 96,
                      fit: BoxFit.cover,
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 24),
              Text(
                'Incoming call from $callerLabel',
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 20,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const SizedBox(height: 8),
              const Text(
                'Voice call',
                style: TextStyle(color: Colors.white70, fontSize: 15),
              ),
              const Spacer(),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 48),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                  children: [
                    _ActionButton(
                      icon: Icons.call_end_rounded,
                      label: 'Decline',
                      color: AppColors.error,
                      onTap: _decline,
                    ),
                    _ActionButton(
                      icon: Icons.call_rounded,
                      label: 'Accept',
                      color: AppColors.success,
                      onTap: _accept,
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 64),
            ],
          ),
        ),
      ),
    );
  }
}

class _ActionButton extends StatelessWidget {
  const _ActionButton({
    required this.icon,
    required this.label,
    required this.color,
    required this.onTap,
  });

  final IconData icon;
  final String label;
  final Color color;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        GestureDetector(
          onTap: onTap,
          child: Container(
            width: 68,
            height: 68,
            decoration: BoxDecoration(shape: BoxShape.circle, color: color),
            child: Icon(icon, color: Colors.white, size: 30),
          ),
        ),
        const SizedBox(height: 10),
        Text(label, style: const TextStyle(color: Colors.white70, fontSize: 13)),
      ],
    );
  }
}

enum _CallStatus { ringing, connecting, connected }

// Lightweight wrapper so we can push a full-screen call UI via Navigator
class CallScreenWrapper extends ConsumerStatefulWidget {
  const CallScreenWrapper({super.key, required this.rideId, this.isCallee = false});
  final String rideId;
  final bool isCallee;

  @override
  ConsumerState<CallScreenWrapper> createState() => _CallScreenWrapperState();
}

class _CallScreenWrapperState extends ConsumerState<CallScreenWrapper> {
  bool _muted = false;
  bool _speakerOn = false;
  int _seconds = 0;
  late _CallStatus _status;
  bool _ended = false;
  Timer? _ringTimeout;
  Timer? _clock;
  late final CallSignalApi _api;

  @override
  void initState() {
    super.initState();
    _api = ref.read(callSignalApiProvider);
    _status = widget.isCallee ? _CallStatus.connecting : _CallStatus.ringing;
    final service = CallService.instance;
    service.onCallEnded = _onEnded;
    service.onCallConnected = _onConnected;
    if (!widget.isCallee) {
      // Play ringback tone while waiting for the other party to pick up (caller only).
      CallSoundPlayer.instance.play();
      _ringTimeout = Timer(CallTimings.ringTimeout, _onRingTimeout);
    }
    // The call ended before this screen was shown (the caller gave up while it
    // was being opened): close it straight away instead of waiting forever.
    if (service.hasEnded) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _endCall(notifyBackend: false));
    }
  }

  @override
  void dispose() {
    _ringTimeout?.cancel();
    _clock?.cancel();
    CallSoundPlayer.instance.stop();
    final service = CallService.instance;
    if (service.onCallEnded == _onEnded) service.onCallEnded = null;
    if (service.onCallConnected == _onConnected) service.onCallConnected = null;
    if (!_ended) {
      // Removed from under the call (the ride ended and its screens were
      // replaced): still stop the microphone and tell the other side.
      _ended = true;
      _api.end(widget.rideId).catchError((_) {});
      service.hangUp();
    }
    super.dispose();
  }

  void _onConnected() {
    if (!mounted || _ended) return;
    _ringTimeout?.cancel();
    CallSoundPlayer.instance.stop();
    setState(() => _status = _CallStatus.connected);
    _clock ??= Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() => _seconds++);
    });
  }

  /// Nobody answered in time: end it as missed (the server tells the callee).
  void _onRingTimeout() {
    if (_status == _CallStatus.ringing) _endCall();
  }

  /// The call ended on the other side, failed, or was declined.
  void _onEnded() => _endCall(notifyBackend: false);

  /// The one way out of a call, whatever ended it: local hang-up, back
  /// gesture, remote end, decline, timeout or failure. Runs once; closes this
  /// screen's own route (and only it) first, then stops the call.
  ///
  /// The old screen popped once from the hang-up button and once more from the
  /// end callback fired by closing the signalling socket; while the first pop
  /// was still animating the screen was still mounted, so the second pop
  /// removed the ride screen beneath it, leaving an empty navigator (blank).
  Future<void> _endCall({bool notifyBackend = true}) async {
    if (_ended) return;
    _ended = true;
    _ringTimeout?.cancel();
    _clock?.cancel();
    CallSoundPlayer.instance.stop();
    if (mounted) ref.read(callAnsweredProvider.notifier).state = false;
    if (notifyBackend) _api.end(widget.rideId).catchError((_) {});
    _closeOwnRoute();
    await CallService.instance.hangUp();
  }

  /// Removes this call screen's route, exactly once, without touching any
  /// other route (the ride screen stays as it was).
  void _closeOwnRoute() {
    if (!mounted) return;
    final route = ModalRoute.of(context);
    if (route == null || !route.isActive) return;
    final navigator = Navigator.of(context);
    if (route.isCurrent) {
      navigator.pop();
    } else {
      navigator.removeRoute(route);
    }
  }

  String get _statusText {
    switch (_status) {
      case _CallStatus.ringing:
        return 'Ringing…';
      case _CallStatus.connecting:
        return 'Connecting…';
      case _CallStatus.connected:
        final m = _seconds ~/ 60;
        final s = _seconds % 60;
        return '${m.toString().padLeft(2, '0')}:${s.toString().padLeft(2, '0')}';
    }
  }

  @override
  Widget build(BuildContext context) {
    if (!widget.isCallee) {
      ref.listen<bool>(callAnsweredProvider, (_, answered) {
        if (answered && mounted && !_ended && _status == _CallStatus.ringing) {
          _ringTimeout?.cancel();
          CallSoundPlayer.instance.stop();
          setState(() => _status = _CallStatus.connecting);
        }
      });
    }

    return PopScope(
      canPop: false,
      // Back button ends the call; _endCall closes the screen itself.
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _endCall();
      },
      child: Scaffold(
        backgroundColor: AppColors.primaryDark,
        body: SafeArea(
          child: Column(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              const SizedBox(height: 48),
              Column(
                children: [
                  CircleAvatar(
                    radius: 52,
                    backgroundColor: Colors.white,
                    child: ClipOval(
                      child: Image.asset(
                        'assets/images/ridericon.jpg',
                        width: 104,
                        height: 104,
                        fit: BoxFit.cover,
                      ),
                    ),
                  ),
                  const SizedBox(height: 20),
                  const Text(
                    'Customer',
                    style: TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w700),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    _statusText,
                    style: const TextStyle(color: Colors.white60, fontSize: 15),
                  ),
                ],
              ),
              Padding(
                padding: const EdgeInsets.only(bottom: 56),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                  children: [
                    _ControlButton(
                      icon: _muted ? Icons.mic_off_rounded : Icons.mic_rounded,
                      label: _muted ? 'Unmute' : 'Mute',
                      onTap: () {
                        CallService.instance.toggleMute();
                        setState(() => _muted = !_muted);
                      },
                    ),
                    GestureDetector(
                      key: const Key('call-hang-up'),
                      onTap: _endCall,
                      child: Container(
                        width: 72,
                        height: 72,
                        decoration: BoxDecoration(
                          shape: BoxShape.circle,
                          color: AppColors.error,
                        ),
                        child: const Icon(Icons.call_end_rounded, color: Colors.white, size: 32),
                      ),
                    ),
                    _ControlButton(
                      icon: _speakerOn ? Icons.volume_up_rounded : Icons.volume_off_rounded,
                      label: _speakerOn ? 'Speaker On' : 'Speaker',
                      onTap: () async {
                        await CallService.instance.toggleSpeaker();
                        setState(() => _speakerOn = !_speakerOn);
                      },
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ControlButton extends StatelessWidget {
  const _ControlButton({required this.icon, required this.label, required this.onTap});
  final IconData icon;
  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Column(
        children: [
          Container(
            width: 56,
            height: 56,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: Colors.white.withValues(alpha: 0.12),
            ),
            child: Icon(icon, color: Colors.white, size: 26),
          ),
          const SizedBox(height: 8),
          Text(label, style: const TextStyle(color: Colors.white60, fontSize: 12)),
        ],
      ),
    );
  }
}
