import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/api/api_endpoints.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../../core/network/dio_client.dart';
import '../../../../core/network/token_refresh_service.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/animated_focus_glow.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../call/call_service.dart';
import '../../../call/incoming_call_overlay.dart';
import '../trip_action_flow.dart';
import '../trip_action_strings.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Model
// ─────────────────────────────────────────────────────────────────────────────

class ChatMessage {
  const ChatMessage({
    required this.id,
    required this.rideId,
    required this.senderId,
    required this.senderRole,
    required this.message,
    required this.timestamp,
  });

  final String id;
  final String rideId;
  final String senderId;
  final String senderRole;
  final String message;
  final DateTime timestamp;

  factory ChatMessage.fromJson(Map<String, dynamic> json) {
    return ChatMessage(
      id: json['id']?.toString() ?? '',
      rideId: json['rideId']?.toString() ?? '',
      senderId: json['senderId']?.toString() ?? '',
      senderRole: json['senderRole']?.toString() ?? '',
      message: json['message']?.toString() ?? '',
      timestamp: json['timestamp'] != null
          ? DateTime.tryParse(json['timestamp'].toString()) ?? DateTime.now()
          : DateTime.now(),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

class ChatScreen extends ConsumerStatefulWidget {
  const ChatScreen({
    super.key,
    required this.rideId,
    required this.customerName,
  });

  final String rideId;
  final String customerName;

  @override
  ConsumerState<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends ConsumerState<ChatScreen> {
  final _textController = TextEditingController();
  final _scrollController = ScrollController();

  late final Dio _dio;
  Timer? _pollTimer;
  List<ChatMessage> _messages = [];
  bool _sending = false;
  bool _loading = true;
  String? _driverId;

  @override
  void initState() {
    super.initState();
    _dio = ref.read(rideServiceDioProvider);
    _loadDriverId();
    _fetchMessages();
    _pollTimer = Timer.periodic(const Duration(seconds: 2), (_) {
      _fetchMessages(silent: true);
    });
  }

  Future<void> _loadDriverId() async {
    final id = await ref.read(secureStorageProvider).getDriverId();
    if (mounted) setState(() => _driverId = id);
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    _textController.dispose();
    _scrollController.dispose();
    super.dispose();
  }

  Future<void> _fetchMessages({bool silent = false}) async {
    try {
      final response = await _dio.get(RideServiceEndpoints.chat(widget.rideId));
      final raw = response.data;
      final List<dynamic> data;
      if (raw is List) {
        data = raw;
      } else if (raw is Map && raw['object'] is List) {
        data = raw['object'] as List;
      } else {
        data = const [];
      }
      final messages = data
          .whereType<Map>()
          .map((e) => ChatMessage.fromJson(Map<String, dynamic>.from(e)))
          .toList()
        ..sort((a, b) => a.timestamp.compareTo(b.timestamp));

      if (!mounted) return;
      final hadMessages = _messages.isNotEmpty;
      setState(() {
        _messages = messages;
        _loading = false;
      });
      if (messages.length > (hadMessages ? _messages.length : 0)) {
        _scrollToBottom();
      }
    } catch (_) {
      if (!mounted) return;
      if (!silent) setState(() => _loading = false);
    }
  }

  Future<void> _sendMessage() async {
    final text = _textController.text.trim();
    if (text.isEmpty || _sending) return;
    if (_driverId == null) {
      // The id may not be loaded yet; read it once more before giving up.
      await _loadDriverId();
      if (!mounted) return;
      if (_driverId == null) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text(TripActionStrings.chatSessionMissing)),
        );
        return;
      }
    }

    setState(() => _sending = true);
    _textController.clear();

    try {
      // senderId/senderRole are derived server-side from the JWT principal —
      // Rider_RideService's ChatController only takes the message text itself.
      await _dio.post(
        RideServiceEndpoints.chat(widget.rideId),
        data: {'message': text},
      );
      await _fetchMessages(silent: true);
      _scrollToBottom();
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Failed to send message. Please try again.')),
      );
      _textController.text = text;
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  /// A call is being set up: a second tap must not open a second call screen.
  bool _calling = false;

  Future<void> _initiateCall() async {
    if (_calling) return;
    _calling = true;
    try {
      // callerRole is derived server-side from the JWT principal — no body needed.
      await ref
          .read(rideServiceDioProvider)
          .post(RideServiceEndpoints.callInitiate(widget.rideId));
      final storage = ref.read(secureStorageProvider);
      final driverId = await storage.getDriverId();
      final token = await ref.read(tokenRefreshServiceProvider).getValidAccessToken();
      if (driverId == null || token == null) {
        _showError(TripActionStrings.callSessionMissing);
        return;
      }
      await CallService.instance.startCall(rideId: widget.rideId, userId: driverId, token: token);
      if (!mounted) return;
      Navigator.of(context, rootNavigator: true).push(
        MaterialPageRoute(
          builder: (_) => CallScreenWrapper(rideId: widget.rideId),
          fullscreenDialog: true,
        ),
      );
    } catch (error) {
      _showError(callErrorMessage(error));
    } finally {
      _calling = false;
    }
  }

  void _showError(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }

  void _scrollToBottom() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || !_scrollController.hasClients) return;
      _scrollController.animateTo(
        _scrollController.position.maxScrollExtent,
        duration: const Duration(milliseconds: 300),
        curve: Curves.easeOut,
      );
    });
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;

    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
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
        leading: IconButton(
          icon: const Icon(Icons.arrow_back_rounded),
          onPressed: () {
            if (Navigator.canPop(context)) Navigator.pop(context);
          },
        ),
        title: Text(
          widget.customerName,
          style: const TextStyle(
            color: Colors.white,
            fontWeight: FontWeight.w800,
            fontSize: 16,
          ),
        ),
        actions: [
          IconButton(
            icon: const Icon(Icons.call_rounded, color: Colors.white),
            tooltip: 'Voice call',
            onPressed: _initiateCall,
          ),
        ],
      ),
      body: Column(
        children: [
          Expanded(
            child: _loading
                ? const _ChatSkeleton()
                : _messages.isEmpty
                    ? const AppEmptyState(
                        icon: Icons.chat_bubble_outline_rounded,
                        title: 'No messages yet',
                        subtitle: 'Say hello — messages sync with the passenger in real time.',
                      )
                    : ListView.builder(
                        controller: _scrollController,
                        padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
                        keyboardDismissBehavior:
                            ScrollViewKeyboardDismissBehavior.onDrag,
                        itemCount: _messages.length,
                        itemBuilder: (context, index) {
                          final msg = _messages[index];
                          final isDriver =
                              msg.senderRole.toUpperCase() == ActorRoles.driver;
                          return _ChatBubble(
                            message: msg,
                            isDriver: isDriver,
                          );
                        },
                      ),
          ),
          _InputBar(
            controller: _textController,
            sending: _sending,
            onSend: _sendMessage,
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Chat loading skeleton — alternating bubble widths, no bare spinner
// ─────────────────────────────────────────────────────────────────────────────

class _ChatSkeleton extends StatelessWidget {
  const _ChatSkeleton();

  static const _widths = [0.55, 0.35, 0.62, 0.42];

  @override
  Widget build(BuildContext context) {
    return ListView.separated(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
      itemCount: _widths.length,
      separatorBuilder: (_, __) => const SizedBox(height: 12),
      itemBuilder: (context, index) {
        final fromDriver = index.isEven;
        return Align(
          alignment: fromDriver ? Alignment.centerRight : Alignment.centerLeft,
          child: SkeletonBox(
            width: MediaQuery.sizeOf(context).width * _widths[index],
            height: 40,
            borderRadius: BorderRadius.circular(16),
          ),
        );
      },
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Chat bubble
// ─────────────────────────────────────────────────────────────────────────────

class _ChatBubble extends StatelessWidget {
  const _ChatBubble({required this.message, required this.isDriver});

  final ChatMessage message;
  final bool isDriver;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final timeStr = formatInZone(message.timestamp, 'HH:mm');

    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Row(
        mainAxisAlignment:
            isDriver ? MainAxisAlignment.end : MainAxisAlignment.start,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          if (!isDriver) ...[
            CircleAvatar(
              radius: 14,
              backgroundColor: palette.accentBlue.withValues(alpha: 0.15),
              child: Icon(Icons.person_rounded,
                  size: 16, color: palette.accentBlue),
            ),
            const SizedBox(width: 8),
          ],
          Column(
            crossAxisAlignment:
                isDriver ? CrossAxisAlignment.end : CrossAxisAlignment.start,
            children: [
              Text(
                isDriver ? 'You' : 'Customer',
                style: TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w600,
                  color: isDriver ? palette.primary : palette.accentBlue,
                ),
              ),
              const SizedBox(height: 2),
              ConstrainedBox(
                constraints: BoxConstraints(
                  maxWidth: MediaQuery.sizeOf(context).width * 0.68,
                ),
                child: Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                  decoration: BoxDecoration(
                    color: isDriver ? palette.primary : palette.card,
                    borderRadius: BorderRadius.only(
                      topLeft: const Radius.circular(18),
                      topRight: const Radius.circular(18),
                      bottomLeft: Radius.circular(isDriver ? 18 : 4),
                      bottomRight: Radius.circular(isDriver ? 4 : 18),
                    ),
                    border: isDriver ? null : Border.all(color: palette.border),
                    boxShadow: [
                      BoxShadow(
                        color: Colors.black.withValues(alpha: 0.07),
                        blurRadius: 6,
                        offset: const Offset(0, 2),
                      ),
                    ],
                  ),
                  child: Text(
                    message.message,
                    style: TextStyle(
                      color:
                          isDriver ? palette.textOnPrimary : palette.textPrimary,
                      fontSize: 14,
                      fontWeight: FontWeight.w500,
                      height: 1.4,
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 3),
              Text(
                timeStr,
                style: TextStyle(
                  fontSize: 10,
                  color: palette.textMuted,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ],
          ),
          if (isDriver) const SizedBox(width: 4),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Input bar
// ─────────────────────────────────────────────────────────────────────────────

class _InputBar extends StatefulWidget {
  const _InputBar({
    required this.controller,
    required this.sending,
    required this.onSend,
  });

  final TextEditingController controller;
  final bool sending;
  final VoidCallback onSend;

  @override
  State<_InputBar> createState() => _InputBarState();
}

class _InputBarState extends State<_InputBar> {
  final _focusNode = FocusNode();

  @override
  void dispose() {
    _focusNode.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        border: Border(top: BorderSide(color: palette.border)),
      ),
      padding: EdgeInsets.fromLTRB(
          16, 10, 16, 10 + MediaQuery.of(context).viewInsets.bottom),
      child: SafeArea(
        top: false,
        child: Row(
          children: [
            Expanded(
              child: AnimatedFocusGlow(
                focusNode: _focusNode,
                borderRadius: 24,
                child: TextField(
                  controller: widget.controller,
                  focusNode: _focusNode,
                  minLines: 1,
                  maxLines: 4,
                  textCapitalization: TextCapitalization.sentences,
                  textInputAction: TextInputAction.send,
                  onSubmitted: (_) => widget.onSend(),
                  decoration: InputDecoration(
                    hintText: 'Type a message…',
                    hintStyle: TextStyle(color: palette.textMuted),
                    filled: true,
                    fillColor: palette.background,
                    contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(24),
                      borderSide: BorderSide(color: palette.border),
                    ),
                    enabledBorder: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(24),
                      borderSide: BorderSide(color: palette.border),
                    ),
                    focusedBorder: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(24),
                      borderSide: BorderSide(color: palette.primary, width: 2),
                    ),
                  ),
                ),
              ),
            ),
            const SizedBox(width: 10),
            GestureDetector(
              onTap: widget.sending ? null : widget.onSend,
              child: AnimatedContainer(
                duration: const Duration(milliseconds: 150),
                curve: Curves.easeOut,
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: widget.sending
                      ? palette.primary.withValues(alpha: 0.50)
                      : palette.primary,
                  shape: BoxShape.circle,
                ),
                child: widget.sending
                    ? const Padding(
                        padding: EdgeInsets.all(12),
                        child: CircularProgressIndicator(
                          strokeWidth: 2,
                          color: Colors.white,
                        ),
                      )
                    : const Icon(Icons.send_rounded,
                        color: Colors.white, size: 20),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
