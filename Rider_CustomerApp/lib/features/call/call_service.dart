import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter_webrtc/flutter_webrtc.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:web_socket_channel/web_socket_channel.dart';

import '../../core/config/app_config.dart';

/// One in-app voice call at a time (WebRTC audio + the ride's signalling socket).
///
/// Every way a call can end (local hang-up, the peer's `hangup` /
/// `peer_disconnected` frame, the ride topic's `call_ended` / `call_declined`,
/// a signalling error or a failed peer connection) reaches the call screen
/// through [onCallEnded] at most once per call. Several of them usually arrive
/// for the same end, and each one used to close the call screen again, which
/// removed the ride screen beneath it and left a blank screen.
class CallService {
  static CallService _instance = CallService._();

  /// The app-wide call service.
  static CallService get instance => _instance;

  /// Replaces the app-wide instance (tests only).
  @visibleForTesting
  static set instance(CallService service) => _instance = service;

  CallService._();

  /// For test doubles that replace the WebRTC parts.
  @visibleForTesting
  CallService.forTesting();

  WebSocketChannel? _channel;
  RTCPeerConnection? _peerConnection;
  MediaStream? _localStream;
  String? _peerId;
  bool _peerConnected = false;

  /// True from [startCall] until [hangUp].
  bool _sessionOpen = false;
  bool _endNotified = false;

  VoidCallback? onCallEnded;
  VoidCallback? onCallConnected;

  static const _rtcConfig = {
    'iceServers': [
      {'urls': 'stun:stun.l.google.com:19302'},
      {'urls': 'stun:stun1.l.google.com:19302'},
    ],
  };

  Future<void> startCall({
    required String rideId,
    required String userId,
    required String token,
  }) async {
    await hangUp();
    try {
      await [Permission.microphone].request();

      _localStream = await navigator.mediaDevices.getUserMedia({'audio': true, 'video': false});

      await _createPeerConnection();
      openSession();
      _connectSignaling(rideId, token);
    } catch (_) {
      await hangUp();
      rethrow;
    }
  }

  /// Marks a new call as running, so that its end is reported once.
  @protected
  void openSession() {
    _sessionOpen = true;
    _endNotified = false;
  }

  /// Whether the current call has already ended (or none is running). A call
  /// screen opened after that closes at once instead of waiting forever.
  bool get hasEnded => !_sessionOpen || _endNotified;

  /// The other side ended, declined or missed the call (ride topic
  /// `call_ended` / `call_declined`). Repeated or late signals are ignored.
  void notifyRemoteEnd() => notifyEnded();

  /// Reports the end of the running call to [onCallEnded], exactly once.
  @protected
  void notifyEnded() {
    if (!_sessionOpen || _endNotified) return;
    _endNotified = true;
    onCallEnded?.call();
  }

  void _connectSignaling(String rideId, String token) {
    final uri = Uri.parse('${AppConfig.signalingBaseUrl}/$rideId?token=$token');
    final channel = WebSocketChannel.connect(uri);
    _channel = channel;
    // Frames and close events of a channel this call no longer uses (closed by
    // hangUp, or left from a previous call) are ignored.
    bool isCurrent() => identical(channel, _channel);
    channel.stream.listen(
      (raw) {
        if (isCurrent()) _onSignalingMessage(raw);
      },
      // Only end the call on signaling errors/close if WebRTC hasn't connected yet.
      // Once peer-to-peer audio is flowing the signaling channel can safely close.
      onError: (_) {
        if (isCurrent() && !_peerConnected) notifyEnded();
      },
      onDone: () {
        if (isCurrent() && !_peerConnected) notifyEnded();
      },
    );
  }

  void _onSignalingMessage(dynamic raw) async {
    try {
      final msg = jsonDecode(raw as String) as Map<String, dynamic>;
      final type = msg['type'] as String?;
      switch (type) {
        case 'joined':
          final peerIds = (msg['peerIds'] as List?)?.cast<String>() ?? [];
          if (peerIds.isNotEmpty) {
            _peerId = peerIds.first;
            await _createOffer();
          }
        case 'peer_joined':
          _peerId ??= msg['senderId'] as String?;
        case 'offer':
          await _handleOffer(msg['sdp'] as String, msg['senderId'] as String);
        case 'answer':
          await _handleAnswer(msg['sdp'] as String);
        case 'ice':
          await _handleIce(msg);
        case 'hangup':
        case 'peer_disconnected':
          notifyEnded();
      }
    } catch (_) {}
  }

  Future<void> _createPeerConnection() async {
    final peer = await createPeerConnection(_rtcConfig);
    _peerConnection = peer;

    for (final track in _localStream!.getTracks()) {
      await peer.addTrack(track, _localStream!);
    }

    peer.onIceCandidate = (candidate) {
      if (candidate.candidate == null) return;
      _send({
        'type': 'ice',
        'candidate': candidate.candidate,
        'sdpMid': candidate.sdpMid,
        'sdpMLineIndex': candidate.sdpMLineIndex,
        'targetId': _peerId,
      });
    };

    peer.onConnectionState = (state) {
      if (!identical(peer, _peerConnection)) return;
      if (state == RTCPeerConnectionState.RTCPeerConnectionStateConnected) {
        _peerConnected = true;
        onCallConnected?.call();
      } else if (state == RTCPeerConnectionState.RTCPeerConnectionStateFailed) {
        // disconnected is transient (brief network hiccup); only failed is permanent.
        notifyEnded();
      }
    };
  }

  Future<void> _createOffer() async {
    final offer = await _peerConnection!.createOffer();
    await _peerConnection!.setLocalDescription(offer);
    _send({'type': 'offer', 'sdp': offer.sdp, 'targetId': _peerId});
  }

  Future<void> _handleOffer(String sdp, String senderId) async {
    _peerId = senderId;
    await _peerConnection!.setRemoteDescription(RTCSessionDescription(sdp, 'offer'));
    final answer = await _peerConnection!.createAnswer();
    await _peerConnection!.setLocalDescription(answer);
    _send({'type': 'answer', 'sdp': answer.sdp, 'targetId': _peerId});
  }

  Future<void> _handleAnswer(String sdp) async {
    await _peerConnection!.setRemoteDescription(RTCSessionDescription(sdp, 'answer'));
  }

  Future<void> _handleIce(Map<String, dynamic> msg) async {
    final candidate = msg['candidate'] as String?;
    final sdpMid = msg['sdpMid'] as String?;
    final sdpMLineIndex = msg['sdpMLineIndex'] as int?;
    if (candidate != null) {
      await _peerConnection!.addCandidate(
        RTCIceCandidate(candidate, sdpMid, sdpMLineIndex),
      );
    }
  }

  void _send(Map<String, dynamic> data) {
    _channel?.sink.add(jsonEncode(data));
  }

  bool get isMuted => _localStream?.getAudioTracks().firstOrNull?.enabled == false;

  void toggleMute() {
    final tracks = _localStream?.getAudioTracks();
    if (tracks == null || tracks.isEmpty) return;
    final track = tracks.first;
    track.enabled = !track.enabled;
  }

  bool _speakerOn = false;
  bool get isSpeakerOn => _speakerOn;

  Future<void> toggleSpeaker() async {
    _speakerOn = !_speakerOn;
    await Helper.setSpeakerphoneOn(_speakerOn);
  }

  /// Stops the call: microphone, peer connection and the call's own signalling
  /// socket (the ride's STOMP subscriptions are not touched). Safe to call
  /// repeatedly; closing the socket here no longer reports a second end.
  Future<void> hangUp() async {
    _sessionOpen = false;
    // Explicitly notify the peer before disconnecting so their screen closes
    // immediately without waiting for the server to detect WebSocket closure
    if (_peerId != null) {
      try {
        _send({'type': 'hangup', 'targetId': _peerId});
      } catch (_) {}
    }
    final stream = _localStream;
    final peer = _peerConnection;
    final channel = _channel;
    _channel = null;
    _peerConnection = null;
    _localStream = null;
    _peerId = null;
    _speakerOn = false;
    _peerConnected = false;
    try {
      // Stop audio capture explicitly before disposing the stream
      for (final t in stream?.getTracks() ?? <MediaStreamTrack>[]) {
        await t.stop();
      }
      await peer?.close();
      stream?.dispose();
    } catch (error) {
      debugPrint('CallService.hangUp: $error');
    }
    try {
      channel?.sink.close();
    } catch (_) {}
  }
}
