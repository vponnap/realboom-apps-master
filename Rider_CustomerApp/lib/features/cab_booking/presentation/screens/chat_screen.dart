import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../../../../core/api/api_endpoints.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../../core/network/dio_client.dart';
import '../../../../core/socket/socket_service.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../cab_booking_constants.dart';
import '../ride_call_actions.dart';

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

class ChatScreen extends ConsumerStatefulWidget {
  const ChatScreen({
    super.key,
    required this.rideId,
    required this.currentUserId,
    required this.otherPartyName,
  });

  final String rideId;
  final String currentUserId;
  final String otherPartyName;

  @override
  ConsumerState<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends ConsumerState<ChatScreen> {
  final _messageController = TextEditingController();
  final _scrollController = ScrollController();
  List<ChatMessage> _messages = [];
  bool _sending = false;
  /// Set while the last read of the thread failed; shown as a banner (the
  /// 2-second poll retries, so a snackbar per failure would flood the screen).
  String? _loadError;
  Timer? _pollTimer;
  StompUnsubscribe? _chatUnsub;

  @override
  void initState() {
    super.initState();
    _fetchMessages();
    _pollTimer = Timer.periodic(const Duration(seconds: 2), (_) {
      _fetchMessages();
    });
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _chatUnsub = ref.read(socketServiceProvider).subscribeToRideChat(
        widget.rideId,
        _onWsMessage,
      );
    });
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    _chatUnsub?.call();
    _messageController.dispose();
    _scrollController.dispose();
    super.dispose();
  }

  void _onWsMessage(Map<String, dynamic> data) {
    final msg = ChatMessage.fromJson(data);
    final exists = _messages.any((m) => m.id == msg.id && m.id.isNotEmpty);
    if (!exists && mounted) {
      setState(() => _messages = [..._messages, msg]
        ..sort((a, b) => a.timestamp.compareTo(b.timestamp)));
      _scrollToBottom();
    }
  }

  Future<void> _fetchMessages() async {
    try {
    final response = await ref
        .read(rideServiceDioProvider)
        .get(RideServiceEndpoints.chat(widget.rideId));
      final data = Map<String, dynamic>.from(response.data as Map);
      final list = data['object'] as List? ?? const [];
      final fetched = list
          .whereType<Map>()
          .map((e) => ChatMessage.fromJson(Map<String, dynamic>.from(e)))
          .toList()
        ..sort((a, b) => a.timestamp.compareTo(b.timestamp));
      if (mounted) {
        setState(() {
          _messages = fetched;
          _loadError = null;
        });
        _scrollToBottom();
      }
    } catch (_) {
      if (mounted && _loadError == null) setState(() => _loadError = RideChatStrings.loadFailed);
    }
  }

  Future<void> _sendMessage() async {
    final text = _messageController.text.trim();
    if (text.isEmpty || _sending) return;
    setState(() => _sending = true);
    try {
      // senderId/senderRole are derived server-side from the JWT principal —
      // Rider_RideService's ChatController only takes the message text itself.
      await ref.read(rideServiceDioProvider).post(
        RideServiceEndpoints.chat(widget.rideId),
        data: {'message': text},
      );
      _messageController.clear();
      await _fetchMessages();
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text(RideChatStrings.sendFailed)),
        );
      }
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  Future<void> _initiateCall() => startRideCall(context, ref, widget.rideId);

  void _scrollToBottom() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (_scrollController.hasClients) {
        _scrollController.animateTo(
          _scrollController.position.maxScrollExtent,
          duration: const Duration(milliseconds: 200),
          curve: Curves.easeOut,
        );
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        backgroundColor: AppColors.primary,
        foregroundColor: AppColors.white,
        leading: IconButton(
          icon: Icon(Icons.arrow_back_rounded),
          onPressed: () {
            if (Navigator.canPop(context)) Navigator.pop(context);
          },
        ),
        title: Text(
          widget.otherPartyName,
          style: TextStyle(
            color: AppColors.white,
            fontWeight: FontWeight.w800,
            fontSize: 16,
          ),
        ),
        elevation: 0,
        actions: [
          IconButton(
            icon: const Icon(Icons.call_rounded),
            tooltip: 'Voice call',
            onPressed: _initiateCall,
          ),
        ],
      ),
      body: Column(
        children: [
          if (_loadError != null)
            MaterialBanner(
              content: Text(_loadError!),
              leading: Icon(Icons.wifi_off_rounded, color: palette.error),
              actions: [
                TextButton(onPressed: _fetchMessages, child: const Text(RideChatStrings.retry)),
              ],
            ),
          Expanded(
            child: _messages.isEmpty
                ? Center(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(Icons.chat_bubble_outline_rounded,
                            size: 48, color: palette.textMuted),
                        const SizedBox(height: 12),
                        Text(
                          'No messages yet',
                          style: TextStyle(
                            fontSize: 15,
                            color: palette.textMuted,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                    ),
                  )
                : ListView.builder(
                    controller: _scrollController,
                    padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
                    keyboardDismissBehavior:
                        ScrollViewKeyboardDismissBehavior.onDrag,
                    itemCount: _messages.length,
                    itemBuilder: (context, index) {
                      final msg = _messages[index];
                      final isMe = msg.senderRole.toUpperCase() == ActorRoles.customer;
                      return _ChatBubble(message: msg, isMe: isMe);
                    },
                  ),
          ),
          _ChatInputBar(
            controller: _messageController,
            sending: _sending,
            onSend: _sendMessage,
          ),
        ],
      ),
    );
  }
}

class _ChatBubble extends StatelessWidget {
  const _ChatBubble({required this.message, required this.isMe});

  final ChatMessage message;
  final bool isMe;

  @override
  Widget build(BuildContext context) {
    final timeStr =
        formatInZone(message.timestamp, 'HH:mm');
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Row(
        mainAxisAlignment:
            isMe ? MainAxisAlignment.end : MainAxisAlignment.start,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          if (!isMe) ...[
            CircleAvatar(
              radius: 14,
              backgroundColor: AppColors.orange.withValues(alpha: 0.15),
              child: Icon(Icons.drive_eta_rounded,
                  size: 16, color: AppColors.orange),
            ),
            const SizedBox(width: 8),
          ],
          Column(
            crossAxisAlignment:
                isMe ? CrossAxisAlignment.end : CrossAxisAlignment.start,
            children: [
              Text(
                isMe ? 'You' : 'Driver',
                style: TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w600,
                  color: isMe ? AppColors.primary : AppColors.orange,
                ),
              ),
              const SizedBox(height: 2),
              Container(
                constraints: BoxConstraints(
                  maxWidth: MediaQuery.of(context).size.width * 0.68,
                ),
                padding:
                    const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                decoration: BoxDecoration(
                  color: isMe ? AppColors.primary : palette.card,
                  borderRadius: BorderRadius.only(
                    topLeft: const Radius.circular(18),
                    topRight: const Radius.circular(18),
                    bottomLeft: Radius.circular(isMe ? 18 : 4),
                    bottomRight: Radius.circular(isMe ? 4 : 18),
                  ),
                  border: isMe ? null : Border.all(color: palette.border),
                  boxShadow: [
                    BoxShadow(
                      color: AppColors.black.withValues(alpha: 0.07),
                      blurRadius: 6,
                      offset: const Offset(0, 2),
                    ),
                  ],
                ),
                child: Text(
                  message.message,
                  style: TextStyle(
                    color: isMe ? AppColors.white : AppColors.textPrimary,
                    fontSize: 14,
                    fontWeight: FontWeight.w500,
                    height: 1.4,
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
          if (isMe) const SizedBox(width: 4),
        ],
      ),
    );
  }
}

class _ChatInputBar extends StatelessWidget {
  const _ChatInputBar({
    required this.controller,
    required this.sending,
    required this.onSend,
  });

  final TextEditingController controller;
  final bool sending;
  final VoidCallback onSend;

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
              child: TextField(
                controller: controller,
                minLines: 1,
                maxLines: 4,
                textCapitalization: TextCapitalization.sentences,
                decoration: InputDecoration(
                  hintText: 'Type a message…',
                  hintStyle: TextStyle(color: palette.textMuted),
                  filled: true,
                  fillColor: palette.background,
                  contentPadding: const EdgeInsets.symmetric(
                      horizontal: 16, vertical: 10),
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(28),
                    borderSide: BorderSide(color: palette.border),
                  ),
                  enabledBorder: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(28),
                    borderSide: BorderSide(color: palette.border),
                  ),
                  focusedBorder: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(28),
                    borderSide: BorderSide(color: AppColors.primary),
                  ),
                ),
                onSubmitted: (_) => onSend(),
              ),
            ),
            const SizedBox(width: 10),
            GestureDetector(
              onTap: sending ? null : onSend,
              child: Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: sending
                      ? AppColors.primary.withValues(alpha: 0.50)
                      : AppColors.primary,
                  shape: BoxShape.circle,
                ),
                child: sending
                    ? const Padding(
                        padding: EdgeInsets.all(12),
                        child: CircularProgressIndicator(
                          strokeWidth: 2,
                          color: AppColors.white,
                        ),
                      )
                    : Icon(Icons.send_rounded,
                        color: AppColors.white, size: 20),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
