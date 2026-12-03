import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_ringtone_player/flutter_ringtone_player.dart';

/// Plays looping alarm sound while a ride request dialog is visible.
/// Uses device alarm tone — no custom audio file required.
class RideSoundPlayer {
  RideSoundPlayer._();

  static final instance = RideSoundPlayer._();

  final _player = FlutterRingtonePlayer();
  bool _isPlaying = false;

  /// Start looping alarm. No-op if already playing.
  Future<void> playRideRequestAlert() async {
    // flutter_ringtone_player has no web implementation.
    if (kIsWeb || _isPlaying) return;
    _isPlaying = true;
    try {
      await _player.playAlarm(looping: true, volume: 0.8);
    } catch (_) {
      _isPlaying = false;
    }
  }

  /// Play a single notification tone for ride status events.
  Future<void> playEventSound() async {
    if (kIsWeb) return;
    try {
      await _player.playNotification();
    } catch (_) {}
  }

  /// Stop the looping alarm. Safe to call even when not playing.
  Future<void> stop() async {
    if (kIsWeb || !_isPlaying) return;
    _isPlaying = false;
    try {
      await _player.stop();
    } catch (_) {}
  }
}
