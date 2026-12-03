import 'package:cached_network_image/cached_network_image.dart';
import 'package:cached_network_image_platform_interface/cached_network_image_platform_interface.dart'
    show ImageRenderMethodForWeb;
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/network/auth_headers_provider.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../data/messaging_repository.dart';
import '../../domain/message_models.dart';

/// An attachment inside a chat bubble: images inline, everything else as a
/// file row.
///
/// Bytes come from the authenticated endpoint with the same Bearer header as
/// any other call — the same `authHeadersProvider` + `HttpGet` arrangement
/// `ProfilePhoto` uses, and for the same reason: on web the default `<img>`
/// path cannot send headers at all, so every request would 401.
class MessageAttachmentView extends ConsumerWidget {
  const MessageAttachmentView({
    super.key,
    required this.message,
    required this.isMine,
    this.onTap,
  });

  final Message message;
  final bool isMine;
  final VoidCallback? onTap;

  static String formatBytes(int? bytes) {
    if (bytes == null || bytes <= 0) return '';
    if (bytes < 1024) return '$bytes B';
    if (bytes < 1024 * 1024) return '${(bytes / 1024).toStringAsFixed(0)} KB';
    return '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final fileRef = message.attachmentFileRef;
    if (fileRef == null) return const SizedBox.shrink();

    return message.isImageAttachment
        ? _image(context, ref, fileRef)
        : _file(context);
  }

  Widget _image(BuildContext context, WidgetRef ref, String fileRef) {
    final headersAsync = ref.watch(authHeadersProvider);
    final url = ref.read(messagingRepositoryProvider).attachmentUrl(fileRef);

    Widget placeholder() => Container(
      width: 220,
      height: 160,
      color: Colors.black.withValues(alpha: 0.06),
      alignment: Alignment.center,
      child: const SizedBox(
        width: 22,
        height: 22,
        child: CircularProgressIndicator(strokeWidth: 2),
      ),
    );

    return GestureDetector(
      onTap: onTap,
      child: ClipRRect(
        borderRadius: BorderRadius.circular(14),
        child: headersAsync.when(
          loading: placeholder,
          error: (_, _) => _broken(context),
          data: (headers) => CachedNetworkImage(
            imageUrl: url,
            httpHeaders: headers,
            imageRenderMethodForWeb: ImageRenderMethodForWeb.HttpGet,
            width: 220,
            fit: BoxFit.cover,
            placeholder: (_, _) => placeholder(),
            errorWidget: (_, _, _) => _broken(context),
          ),
        ),
      ),
    );
  }

  Widget _broken(BuildContext context) => Container(
    width: 220,
    height: 120,
    color: Colors.black.withValues(alpha: 0.06),
    alignment: Alignment.center,
    child: Icon(
      PhosphorIconsBold.imageBroken,
      color: context.palette.textMuted,
    ),
  );

  Widget _file(BuildContext context) {
    final palette = context.palette;
    // On a sent bubble the ground is the brand gradient, so the chip has to be
    // light-on-dark; on a received one it sits on the card colour.
    final foreground = isMine ? Colors.white : palette.textPrimary;
    final subdued = isMine
        ? Colors.white.withValues(alpha: 0.75)
        : palette.textMuted;

    return GestureDetector(
      onTap: onTap,
      child: Container(
        constraints: const BoxConstraints(maxWidth: 240),
        padding: const EdgeInsets.all(10),
        decoration: BoxDecoration(
          color: isMine
              ? Colors.white.withValues(alpha: 0.16)
              : palette.background,
          borderRadius: BorderRadius.circular(12),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(PhosphorIconsFill.fileText, size: 26, color: foreground),
            const SizedBox(width: 10),
            Flexible(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    message.attachmentFileName ??
                        AppLocalizations.of(context).chatAttachmentFallback,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: foreground,
                      fontWeight: FontWeight.w700,
                      fontSize: 13,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    formatBytes(message.attachmentSizeBytes),
                    style: TextStyle(color: subdued, fontSize: 11),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
