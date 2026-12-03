import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/premium_dialog.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../providers/photo_controller.dart';
import '../widgets/profile_photo.dart';

/// Full-screen viewer for the owner's own photos — swipe between them, pinch to
/// zoom, and act on the one you're looking at.
///
/// The destructive and primary actions live here as well as on the strip
/// because this is where you can actually see what you're about to act on;
/// picking a main photo from an 84px thumbnail is guesswork.
class PhotoViewerScreen extends ConsumerStatefulWidget {
  const PhotoViewerScreen({
    super.key,
    required this.profileId,
    required this.photoIds,
    required this.initialIndex,
  });

  final String profileId;
  final List<String> photoIds;
  final int initialIndex;

  @override
  ConsumerState<PhotoViewerScreen> createState() => _PhotoViewerScreenState();
}

class _PhotoViewerScreenState extends ConsumerState<PhotoViewerScreen> {
  late final PageController _controller = PageController(
    initialPage: widget.initialIndex,
  );
  late int _index = widget.initialIndex;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  String get _currentPhotoId => widget.photoIds[_index];

  bool get _isPrimary => _index == 0;

  Future<void> _makePrimary() async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final ok = await ref
        .read(photoUploadControllerProvider.notifier)
        .makePrimary(_currentPhotoId);
    if (!mounted) return;
    if (ok) {
      // The list this screen was opened with is now stale — the promoted photo
      // has moved to the front — so hand control back rather than showing a
      // reordered set under the viewer's fingers.
      Navigator.of(context).pop();
      messenger.showSnackBar(
        SnackBar(content: Text(l10n.photoViewerMainPhotoUpdated)),
      );
      return;
    }
    final error = ref.read(photoUploadControllerProvider).error;
    messenger.showSnackBar(
      SnackBar(
        content: Text(
          error != null
              ? friendlyErrorMessage(error)
              : l10n.photoViewerMainPhotoUpdateFailed,
        ),
      ),
    );
  }

  Future<void> _delete() async {
    final l10n = AppLocalizations.of(context);
    final confirmed = await showPremiumConfirmDialog(
      context,
      icon: PhosphorIconsBold.trash,
      title: l10n.myProfileDeletePhotoTitle,
      message: l10n.myProfileDeletePhotoMessage,
      confirmLabel: l10n.myProfileDeletePhotoConfirm,
      destructive: true,
    );
    if (confirmed != true || !mounted) return;

    final messenger = ScaffoldMessenger.of(context);
    final ok = await ref
        .read(photoUploadControllerProvider.notifier)
        .delete(_currentPhotoId);
    if (!mounted) return;
    if (ok) {
      Navigator.of(context).pop();
      return;
    }
    final error = ref.read(photoUploadControllerProvider).error;
    messenger.showSnackBar(
      SnackBar(
        content: Text(
          error != null
              ? friendlyErrorMessage(error)
              : l10n.photoViewerDeleteFailed,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final busy = ref.watch(photoUploadControllerProvider).isLoading;
    final size = MediaQuery.of(context).size;

    return Scaffold(
      // Deliberately near-black regardless of theme: a photo viewer should give
      // the image the whole stage, and the warm ivory background would tint it.
      backgroundColor: const Color(0xFF121212),
      appBar: AppBar(
        backgroundColor: Colors.transparent,
        elevation: 0,
        foregroundColor: Colors.white,
        title: Text(
          l10n.photoViewerIndexOf(_index + 1, widget.photoIds.length),
          style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w600),
        ),
      ),
      body: Column(
        children: [
          Expanded(
            child: PageView.builder(
              controller: _controller,
              itemCount: widget.photoIds.length,
              onPageChanged: (index) => setState(() => _index = index),
              itemBuilder: (context, index) => InteractiveViewer(
                minScale: 1,
                maxScale: 4,
                child: Center(
                  child: ProfilePhoto(
                    profileId: widget.profileId,
                    photoId: widget.photoIds[index],
                    width: size.width,
                    height: size.width,
                    borderRadius: BorderRadius.zero,
                  ),
                ),
              ),
            ),
          ),
          SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(20, 8, 20, 16),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                children: [
                  _ViewerAction(
                    icon: _isPrimary
                        ? PhosphorIconsFill.star
                        : PhosphorIconsBold.star,
                    label: _isPrimary
                        ? l10n.photoViewerMainPhoto
                        : l10n.photoViewerSetAsMain,
                    // Already the main photo: shown as state, not offered again.
                    onTap: _isPrimary || busy ? null : _makePrimary,
                  ),
                  _ViewerAction(
                    icon: PhosphorIconsBold.trash,
                    label: l10n.myProfileDeletePhotoConfirm,
                    destructive: true,
                    onTap: busy ? null : _delete,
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

class _ViewerAction extends StatelessWidget {
  const _ViewerAction({
    required this.icon,
    required this.label,
    required this.onTap,
    this.destructive = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback? onTap;
  final bool destructive;

  @override
  Widget build(BuildContext context) {
    final enabled = onTap != null;
    final color = destructive
        ? const Color(0xFFFF6B6B)
        : Colors.white.withValues(alpha: enabled ? 1 : 0.45);

    return TextButton.icon(
      onPressed: onTap,
      style: TextButton.styleFrom(
        foregroundColor: color,
        disabledForegroundColor: color,
        padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 12),
      ),
      icon: Icon(icon, size: 20),
      label: Text(label, style: const TextStyle(fontWeight: FontWeight.w700)),
    );
  }
}
