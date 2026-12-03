import 'package:flutter/foundation.dart';
import 'package:flutter_ringtone_player/flutter_ringtone_player.dart';

/// Plays and stops the system ringtone for incoming and outgoing calls.
/// flutter_ringtone_player has no web implementation — all calls are no-ops on web.
class CallSoundPlayer {
  CallSoundPlayer._();
  static final instance = CallSoundPlayer._();

  final _player = FlutterRingtonePlayer();
  bool _isPlaying = false;

  Future<void> play() async {
    if (kIsWeb || _isPlaying) return;
    _isPlaying = true;
    try {
      await _player.playRingtone(looping: true, volume: 1.0);
    } catch (_) {
      _isPlaying = false;
    }
  }

  Future<void> stop() async {
    if (kIsWeb || !_isPlaying) return;
    _isPlaying = false;
    try {
      await _player.stop();
    } catch (_) {}
  }
}
