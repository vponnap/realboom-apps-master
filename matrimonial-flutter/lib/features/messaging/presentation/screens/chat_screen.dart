import 'chat_screen.constants.dart';

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';
import 'package:image_picker/image_picker.dart';
import 'package:emoji_picker_flutter/emoji_picker_flutter.dart';
import 'package:file_picker/file_picker.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/premium_dialog.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../profile/presentation/widgets/profile_photo.dart';
import '../../../profile/providers/my_profile_provider.dart';
import '../../domain/message_models.dart';
import '../../data/messaging_repository.dart';
import '../widgets/message_attachment_view.dart';
import '../../providers/conversation_providers.dart';

class ChatScreen extends ConsumerStatefulWidget {
  const ChatScreen({
    super.key,
    required this.otherProfileId,
    required this.otherProfileName,
  });

  final String otherProfileId;
  final String otherProfileName;

  @override
  ConsumerState<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends ConsumerState<ChatScreen> {
  final _textController = TextEditingController();
  final _scrollController = ScrollController();
  Timer? _typingStopTimer;
  Timer? _refreshTimer;
  bool _isTyping = false;

  @override
  void initState() {
    super.initState();
    _textController.addListener(_onTextChanged);
    _scrollController.addListener(_onScroll);
    // Same cadence as the customer web app, so a read receipt or reaction from
    // the other member shows up within seconds.
    _refreshTimer = Timer.periodic(kChatRefreshInterval, (_) {
      ref
          .read(conversationMessagesProvider(widget.otherProfileId).notifier)
          .refreshLatest();
    });
  }

  @override
  void dispose() {
    _typingStopTimer?.cancel();
    _refreshTimer?.cancel();
    _textController.removeListener(_onTextChanged);
    _textController.dispose();
    _scrollController.removeListener(_onScroll);
    _scrollController.dispose();
    super.dispose();
  }

  /// The thread opens on the newest page; scrolling to the top pulls the page
  /// before it. Without this the older history was fetchable but unreachable -
  /// nothing ever called loadEarlier, so a long conversation looked like it
  /// only had its most recent twenty messages.
  void _onScroll() {
    if (!_scrollController.hasClients || _scrollController.offset > 120) return;
    unawaited(
      ref
          .read(conversationMessagesProvider(widget.otherProfileId).notifier)
          .loadEarlier(),
    );
  }

  void _onTextChanged() {
    final notifier = ref.read(
      conversationMessagesProvider(widget.otherProfileId).notifier,
    );
    final hasText = _textController.text.trim().isNotEmpty;
    if (hasText && !_isTyping) {
      _isTyping = true;
      notifier.sendTyping(true);
    }
    _typingStopTimer?.cancel();
    if (hasText) {
      _typingStopTimer = Timer(const Duration(seconds: 2), () {
        _isTyping = false;
        notifier.sendTyping(false);
      });
    } else if (_isTyping) {
      _isTyping = false;
      notifier.sendTyping(false);
    }
  }

  bool _uploading = false;
  bool _emojiOpen = false;

  Future<void> _send() async {
    final text = _textController.text.trim();
    if (text.isEmpty) return;
    _textController.clear();
    _typingStopTimer?.cancel();
    if (_isTyping) {
      _isTyping = false;
      ref
          .read(conversationMessagesProvider(widget.otherProfileId).notifier)
          .sendTyping(false);
    }
    await ref
        .read(conversationMessagesProvider(widget.otherProfileId).notifier)
        .send(widget.otherProfileId, text);
  }

  /// Picks a file, uploads it, then sends a message carrying its ref.
  ///
  /// Any caption already typed rides along, so "photo + words" is one message
  /// rather than two. A failure at either step leaves the text where it was.
  Future<void> _attach(_AttachmentSource source) async {
    final messenger = ScaffoldMessenger.of(context);
    List<int> bytes;
    String filename;

    try {
      switch (source) {
        case _AttachmentSource.camera:
        case _AttachmentSource.gallery:
          final picked = await ImagePicker().pickImage(
            source: source == _AttachmentSource.camera
                ? ImageSource.camera
                : ImageSource.gallery,
            imageQuality: 85,
          );
          if (picked == null) return;
          bytes = await picked.readAsBytes();
          filename = picked.name;
        case _AttachmentSource.document:
          final file = await FilePicker.pickFile(
            type: FileType.custom,
            // Mirrors the server's allowlist so a refusal happens here rather
            // than after uploading the bytes.
            allowedExtensions: const ['pdf', 'doc', 'docx', 'txt'],
          );
          if (file == null) return;
          bytes = await file.readAsBytes();
          filename = file.name;
      }
    } catch (_) {
      if (!mounted) return;
      messenger.showSnackBar(
        SnackBar(
          content: Text(AppLocalizations.of(context).chatCannotOpenAttachment),
        ),
      );
      return;
    }

    if (!mounted) return;
    setState(() => _uploading = true);
    try {
      final attachment = await ref
          .read(messagingRepositoryProvider)
          .uploadAttachment(bytes: bytes, filename: filename);
      if (!mounted) return;

      final caption = _textController.text.trim();
      final sent = await ref
          .read(conversationMessagesProvider(widget.otherProfileId).notifier)
          .send(
            widget.otherProfileId,
            caption,
            attachmentFileRef: attachment.fileRef,
            attachmentFileName: attachment.fileName,
          );
      if (sent) _textController.clear();
    } catch (error) {
      if (!mounted) return;
      messenger.showSnackBar(
        SnackBar(
          content: Text(
            localizedErrorMessage(AppLocalizations.of(context), error),
          ),
        ),
      );
    } finally {
      if (mounted) setState(() => _uploading = false);
    }
  }

  Future<void> _pickAttachmentSource() async {
    final l10n = AppLocalizations.of(context);
    final source = await showModalBottomSheet<_AttachmentSource>(
      context: context,
      showDragHandle: true,
      backgroundColor: context.palette.card,
      builder: (context) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(PhosphorIconsBold.image),
              title: Text(l10n.chatPhoto),
              onTap: () => Navigator.pop(context, _AttachmentSource.gallery),
            ),
            ListTile(
              leading: const Icon(PhosphorIconsBold.camera),
              title: Text(l10n.chatCamera),
              onTap: () => Navigator.pop(context, _AttachmentSource.camera),
            ),
            ListTile(
              leading: const Icon(PhosphorIconsBold.fileText),
              title: Text(l10n.chatDocument),
              subtitle: Text(l10n.chatDocumentSubtitle),
              onTap: () => Navigator.pop(context, _AttachmentSource.document),
            ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
    if (source != null) await _attach(source);
  }

  /// Opens the file outside the app. The URL needs a Bearer token, so this
  /// hands off rather than pretending an in-app viewer exists.
  Future<void> _openAttachment(Message message) async {
    final ref0 = message.attachmentFileRef;
    if (ref0 == null) return;
    final url = ref.read(messagingRepositoryProvider).attachmentUrl(ref0);
    await launchUrl(Uri.parse(url), mode: LaunchMode.externalApplication);
  }

  Future<void> _confirmDelete(Message message) async {
    final l10n = AppLocalizations.of(context);
    final confirmed = await showPremiumConfirmDialog(
      context,
      icon: PhosphorIconsBold.trash,
      title: l10n.chatDeleteMessageTitle,
      message: l10n.chatDeleteMessageMessage,
      confirmLabel: l10n.myProfileDeletePhotoConfirm,
      destructive: true,
    );
    if (confirmed != true) return;
    await ref
        .read(conversationMessagesProvider(widget.otherProfileId).notifier)
        .deleteMessage(message.id);
  }

  /// Long-press sheet: the quick reactions for any message, plus delete for
  /// the member's own.
  Future<void> _showMessageActions(
    Message message, {
    required bool isMine,
    required String? myProfileId,
  }) async {
    final l10n = AppLocalizations.of(context);
    final chosen = await showModalBottomSheet<String>(
      context: context,
      builder: (sheetContext) {
        final mine = message.reactionOf(myProfileId);
        return SafeArea(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 12),
                child: Wrap(
                  spacing: 8,
                  children: [
                    for (final emoji in kQuickReactions)
                      InkWell(
                        borderRadius: BorderRadius.circular(24),
                        onTap: () => Navigator.of(sheetContext).pop(emoji),
                        child: Container(
                          padding: const EdgeInsets.all(8),
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            color: emoji == mine
                                ? Theme.of(sheetContext).colorScheme.primary
                                      .withValues(alpha: 0.18)
                                : null,
                          ),
                          child: Text(
                            emoji,
                            style: const TextStyle(fontSize: 26),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
              if (isMine)
                ListTile(
                  leading: const Icon(PhosphorIconsBold.trash),
                  title: Text(l10n.chatDeleteMessageTitle),
                  onTap: () => Navigator.of(sheetContext).pop(_deleteAction),
                ),
            ],
          ),
        );
      },
    );
    if (chosen == null || !mounted) return;
    if (chosen == _deleteAction) {
      await _confirmDelete(message);
      return;
    }
    final ok = await ref
        .read(conversationMessagesProvider(widget.otherProfileId).notifier)
        .react(message.id, chosen, myProfileId);
    if (!ok && mounted) {
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(l10n.chatTapToRetry)));
    }
  }

  static const _deleteAction = 'action:delete';

  void _scrollToBottom() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_scrollController.hasClients) return;
      _scrollController.animateTo(
        _scrollController.position.maxScrollExtent,
        duration: const Duration(milliseconds: 200),
        curve: Curves.easeOut,
      );
    });
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final myProfileId = ref.watch(myProfileControllerProvider).value?.id;

    ref.listen(conversationMessagesProvider(widget.otherProfileId), (
      previous,
      next,
    ) {
      // Keyed on the newest message rather than the list length: loading older
      // history also grows the list, and jumping to the bottom the moment
      // someone scrolls up to read it makes the history unreadable.
      final previousNewest = previous?.value?.lastOrNull?.id;
      final nextNewest = next.value?.lastOrNull?.id;
      if (nextNewest != null && nextNewest != previousNewest) {
        _scrollToBottom();
      }
    });

    final messagesAsync = ref.watch(
      conversationMessagesProvider(widget.otherProfileId),
    );
    final isOtherTyping = ref.watch(typingStateProvider(widget.otherProfileId));
    final conversations = ref.watch(conversationsProvider).value ?? const [];
    bool? isOnline;
    for (final c in conversations) {
      if (c.otherProfileId == widget.otherProfileId) {
        isOnline = c.otherProfileOnline;
        break;
      }
    }

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: widget.otherProfileName,
        subtitle: isOtherTyping
            ? l10n.chatTyping
            : (isOnline == true ? l10n.chatOnline : null),
        showBackButton: true,
        // Their photo, and the way through to their profile. Reading the id off
        // the conversation list rather than taking it as a route argument keeps
        // this working on a cold deep-link into /chat/:id, where there is no
        // `extra` to carry it.
        leading: AppTapScale(
          onTap: () => context.push('/profile/${widget.otherProfileId}'),
          child: ProfilePhoto(
            profileId: widget.otherProfileId,
            photoId: ref
                .watch(conversationsProvider)
                .value
                ?.where((c) => c.otherProfileId == widget.otherProfileId)
                .firstOrNull
                ?.otherProfilePhotoId,
            size: 36,
            borderRadius: BorderRadius.circular(18),
          ),
        ),
      ),
      body: Column(
        children: [
          Expanded(
            child: messagesAsync.when(
              loading: () => const AppLoading(),
              error: (e, _) => AppErrorState(
                message: friendlyErrorMessage(e),
                onRetry: () => ref.invalidate(
                  conversationMessagesProvider(widget.otherProfileId),
                ),
              ),
              data: (messages) {
                if (messages.isEmpty) {
                  return AppEmptyState(
                    icon: PhosphorIconsBold.chatCircle,
                    title: l10n.chatSayHello,
                    subtitle: l10n.chatStartConversation,
                  );
                }
                return ListView.builder(
                  controller: _scrollController,
                  padding: const EdgeInsets.all(16),
                  itemCount: messages.length,
                  itemBuilder: (context, index) {
                    final message = messages[index];
                    final isMine = message.senderProfileId == myProfileId;
                    final bubbleRadius = BorderRadius.only(
                      topLeft: const Radius.circular(18),
                      topRight: const Radius.circular(18),
                      bottomLeft: Radius.circular(isMine ? 18 : 4),
                      bottomRight: Radius.circular(isMine ? 4 : 18),
                    );
                    return Align(
                      alignment: isMine
                          ? Alignment.centerRight
                          : Alignment.centerLeft,
                      child: GestureDetector(
                        // A failed message is the one bubble worth tapping:
                        // it is the only way back from a send that never
                        // landed.
                        onTap: message.sendState == MessageSendState.failed
                            ? () => ref
                                  .read(
                                    conversationMessagesProvider(
                                      widget.otherProfileId,
                                    ).notifier,
                                  )
                                  .retryFailed(widget.otherProfileId, message)
                            : null,
                        onSecondaryTap:
                            message.deleted ||
                                message.sendState != MessageSendState.sent
                            ? null
                            : () => _showMessageActions(
                                message,
                                isMine: isMine,
                                myProfileId: myProfileId,
                              ),
                        onLongPress:
                            message.deleted ||
                                message.sendState != MessageSendState.sent
                            ? null
                            : () => _showMessageActions(
                                message,
                                isMine: isMine,
                                myProfileId: myProfileId,
                              ),
                        child: Container(
                          margin: const EdgeInsets.only(bottom: 12),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 16,
                            vertical: 11,
                          ),
                          constraints: BoxConstraints(
                            maxWidth: MediaQuery.of(context).size.width * 0.75,
                          ),
                          decoration: BoxDecoration(
                            gradient: isMine
                                ? LinearGradient(
                                    begin: Alignment.topLeft,
                                    end: Alignment.bottomRight,
                                    colors: [
                                      palette.kumkum,
                                      AppColors.pasupuDark,
                                    ],
                                  )
                                : null,
                            color: isMine ? null : palette.card,
                            borderRadius: bubbleRadius,
                            border: isMine
                                ? null
                                : Border.all(color: palette.border),
                            boxShadow: [
                              BoxShadow(
                                color: (isMine ? palette.kumkum : Colors.black)
                                    .withValues(alpha: isMine ? 0.18 : 0.04),
                                blurRadius: 10,
                                offset: const Offset(0, 4),
                              ),
                            ],
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.end,
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              // Attachment above the caption, the way every
                              // chat app orders them.
                              if (!message.deleted && message.hasAttachment)
                                Padding(
                                  padding: EdgeInsets.only(
                                    bottom: (message.content ?? '').isEmpty
                                        ? 0
                                        : 8,
                                  ),
                                  child: MessageAttachmentView(
                                    message: message,
                                    isMine: isMine,
                                    onTap: () => _openAttachment(message),
                                  ),
                                ),
                              // An attachment with no caption has no text to
                              // render; an empty Text would still take a line.
                              if (message.deleted ||
                                  (message.content ?? '').isNotEmpty)
                                Text(
                                  message.deleted
                                      ? l10n.chatMessageDeleted
                                      : (message.content ?? ''),
                                  style: TextStyle(
                                    color: isMine
                                        ? Colors.white.withValues(
                                            alpha: message.deleted ? 0.7 : 1,
                                          )
                                        : palette.textPrimary.withValues(
                                            alpha: message.deleted ? 0.6 : 1,
                                          ),
                                    fontStyle: message.deleted
                                        ? FontStyle.italic
                                        : FontStyle.normal,
                                    height: 1.3,
                                  ),
                                ),
                              if (!message.deleted &&
                                  (message.senderReaction != null ||
                                      message.recipientReaction != null))
                                Padding(
                                  padding: const EdgeInsets.only(top: 4),
                                  child: Text(
                                    [
                                      ?message.senderReaction,
                                      ?message.recipientReaction,
                                    ].join(' '),
                                    style: const TextStyle(fontSize: 15),
                                  ),
                                ),
                              const SizedBox(height: 4),
                              Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  // Long-press and right-click are invisible, so
                                  // each sent message also shows a button.
                                  if (!message.deleted &&
                                      message.sendState ==
                                          MessageSendState.sent) ...[
                                    InkResponse(
                                      radius: 16,
                                      onTap: () => _showMessageActions(
                                        message,
                                        isMine: isMine,
                                        myProfileId: myProfileId,
                                      ),
                                      child: Tooltip(
                                        message: MaterialLocalizations.of(
                                          context,
                                        ).showMenuTooltip,
                                        child: Icon(
                                          PhosphorIconsBold.smiley,
                                          size: 15,
                                          color: isMine
                                              ? Colors.white.withValues(
                                                  alpha: 0.8,
                                                )
                                              : palette.textMuted,
                                        ),
                                      ),
                                    ),
                                    const SizedBox(width: 8),
                                  ],
                                  Text(
                                    formatInZone(message.sentAt, 'Hm'),
                                    style: TextStyle(
                                      fontSize: 10.5,
                                      color: isMine
                                          ? Colors.white.withValues(alpha: 0.75)
                                          : palette.textMuted,
                                    ),
                                  ),
                                  // A socket send has no reply frame, so the
                                  // tick is the only signal that it landed.
                                  if (isMine &&
                                      message.sendState !=
                                          MessageSendState.sent) ...[
                                    const SizedBox(width: 5),
                                    if (message.sendState ==
                                        MessageSendState.failed) ...[
                                      Text(
                                        l10n.chatTapToRetry,
                                        style: const TextStyle(
                                          fontSize: 10.5,
                                          color: Colors.white,
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                      const SizedBox(width: 4),
                                    ],
                                    Icon(
                                      message.sendState ==
                                              MessageSendState.failed
                                          ? PhosphorIconsBold.warningCircle
                                          : PhosphorIconsBold.clock,
                                      size: 11,
                                      color:
                                          message.sendState ==
                                              MessageSendState.failed
                                          ? Colors.white
                                          : Colors.white.withValues(alpha: 0.7),
                                    ),
                                  ],
                                  // Sent / seen, like the web app: one tick once
                                  // stored, two light-blue ticks once read.
                                  if (isMine &&
                                      !message.deleted &&
                                      message.sendState ==
                                          MessageSendState.sent) ...[
                                    const SizedBox(width: 5),
                                    Semantics(
                                      label: message.readAt != null
                                          ? l10n.chatStatusRead
                                          : l10n.chatStatusSent,
                                      child: Icon(
                                        message.readAt != null
                                            ? PhosphorIconsBold.checks
                                            : PhosphorIconsBold.check,
                                        size: 14,
                                        color: message.readAt != null
                                            ? kChatReadTickColor
                                            : Colors.white.withValues(
                                                alpha: 0.75,
                                              ),
                                      ),
                                    ),
                                  ],
                                ],
                              ),
                            ],
                          ),
                        ),
                      ),
                    );
                  },
                );
              },
            ),
          ),
          SafeArea(
            top: false,
            child: Container(
              padding: const EdgeInsets.fromLTRB(12, 10, 12, 12),
              decoration: BoxDecoration(
                color: palette.card,
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withValues(alpha: 0.05),
                    blurRadius: 12,
                    offset: const Offset(0, -4),
                  ),
                ],
              ),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  _ComposerAction(
                    icon: PhosphorIconsBold.paperclip,
                    onTap: _uploading ? null : _pickAttachmentSource,
                    busy: _uploading,
                  ),
                  _ComposerAction(
                    icon: _emojiOpen
                        ? PhosphorIconsBold.keyboard
                        : PhosphorIconsBold.smiley,
                    // Closing the software keyboard first stops the two
                    // fighting over the same space as the panel opens.
                    onTap: () {
                      FocusScope.of(context).unfocus();
                      setState(() => _emojiOpen = !_emojiOpen);
                    },
                  ),
                  Expanded(
                    child: Container(
                      constraints: const BoxConstraints(maxHeight: 120),
                      decoration: BoxDecoration(
                        color: palette.background,
                        borderRadius: BorderRadius.circular(24),
                        border: Border.all(color: palette.border),
                      ),
                      child: TextField(
                        controller: _textController,
                        textInputAction: TextInputAction.send,
                        minLines: 1,
                        maxLines: 4,
                        decoration: InputDecoration(
                          hintText: l10n.chatTypeMessage,
                          filled: false,
                          border: InputBorder.none,
                          contentPadding: EdgeInsets.symmetric(
                            horizontal: 18,
                            vertical: 12,
                          ),
                        ),
                        onTap: () {
                          if (_emojiOpen) setState(() => _emojiOpen = false);
                        },
                        onSubmitted: (_) => _send(),
                      ),
                    ),
                  ),
                  const SizedBox(width: 10),
                  AppTapScale(
                    onTap: _send,
                    child: Container(
                      width: 46,
                      height: 46,
                      decoration: BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.topLeft,
                          end: Alignment.bottomRight,
                          colors: [palette.kumkum, palette.pasupu],
                        ),
                        shape: BoxShape.circle,
                        boxShadow: [
                          BoxShadow(
                            color: palette.kumkum.withValues(alpha: 0.3),
                            blurRadius: 12,
                            offset: const Offset(0, 6),
                          ),
                        ],
                      ),
                      alignment: Alignment.center,
                      child: const Icon(
                        PhosphorIconsBold.paperPlaneTilt,
                        color: Colors.white,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
          // Sits below the composer and takes the keyboard's place, rather
          // than floating over the conversation.
          if (_emojiOpen)
            SizedBox(
              height: 280,
              child: EmojiPicker(
                onEmojiSelected: (_, emoji) {
                  // Appended to the field rather than sent: an emoji is part of
                  // a message, not a message.
                  _textController
                    ..text = _textController.text + emoji.emoji
                    ..selection = TextSelection.collapsed(
                      offset: _textController.text.length,
                    );
                },
                onBackspacePressed: () {
                  final text = _textController.text;
                  if (text.isEmpty) return;
                  _textController
                    ..text = text.characters.skipLast(1).toString()
                    ..selection = TextSelection.collapsed(
                      offset: _textController.text.length,
                    );
                },
                config: Config(
                  height: 280,
                  emojiViewConfig: const EmojiViewConfig(emojiSizeMax: 28),
                  categoryViewConfig: CategoryViewConfig(
                    indicatorColor: palette.kumkum,
                    iconColorSelected: palette.kumkum,
                  ),
                  bottomActionBarConfig: const BottomActionBarConfig(
                    enabled: false,
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

/// A round composer button — paperclip, emoji toggle.
class _ComposerAction extends StatelessWidget {
  const _ComposerAction({
    required this.icon,
    required this.onTap,
    this.busy = false,
  });

  final IconData icon;
  final VoidCallback? onTap;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.only(right: 4, bottom: 2),
      child: AppTapScale(
        onTap: onTap,
        child: SizedBox(
          width: 40,
          height: 46,
          child: busy
              ? const Center(
                  child: SizedBox(
                    width: 18,
                    height: 18,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  ),
                )
              : Icon(icon, color: palette.textMuted, size: 22),
        ),
      ),
    );
  }
}

/// Where an attachment comes from. Video is absent on purpose - the server
/// refuses it until FileStorageService can hold a file that size.
enum _AttachmentSource { gallery, camera, document }
