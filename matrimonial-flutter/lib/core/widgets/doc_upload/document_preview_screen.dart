import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../l10n/generated/app_localizations.dart';
import 'document_opener.dart';
import 'picked_document.dart';

/// Opens [document] (a photo) full screen so the whole picture can be reviewed:
/// it is fitted to the screen, pinch to zoom, double-tap to zoom in and out, and
/// drag to move around when zoomed. [heroTag] makes the thumbnail grow into it.
Future<void> showDocumentPreview(
  BuildContext context,
  PickedDocument document, {
  Object? heroTag,
}) {
  return Navigator.of(context).push<void>(
    MaterialPageRoute<void>(
      fullscreenDialog: true,
      builder: (_) =>
          DocumentPreviewScreen(document: document, heroTag: heroTag),
    ),
  );
}

class DocumentPreviewScreen extends ConsumerStatefulWidget {
  const DocumentPreviewScreen({
    super.key,
    required this.document,
    this.heroTag,
  });

  final PickedDocument document;
  final Object? heroTag;

  /// Zoom a double-tap goes to from the fitted view.
  static const double doubleTapScale = 2.5;
  static const double maxScale = 6;

  @override
  ConsumerState<DocumentPreviewScreen> createState() =>
      _DocumentPreviewScreenState();
}

class _DocumentPreviewScreenState extends ConsumerState<DocumentPreviewScreen> {
  final _transform = TransformationController();
  Offset _doubleTapAt = Offset.zero;

  @override
  void dispose() {
    _transform.dispose();
    super.dispose();
  }

  bool get _zoomedIn => _transform.value.getMaxScaleOnAxis() > 1.01;

  void _toggleZoom() {
    if (_zoomedIn) {
      _transform.value = Matrix4.identity();
      return;
    }
    // Zooms in around the tapped point, so what was under the finger stays there.
    const scale = DocumentPreviewScreen.doubleTapScale;
    final x = -_doubleTapAt.dx * (scale - 1);
    final y = -_doubleTapAt.dy * (scale - 1);
    _transform.value = Matrix4.identity()
      ..translateByDouble(x, y, 0, 1)
      ..scaleByDouble(scale, scale, 1, 1);
  }

  Widget _image(AppLocalizations l10n) {
    final image = Image.memory(
      widget.document.bytes,
      fit: BoxFit.contain,
      errorBuilder: (context, error, stackTrace) => Padding(
        padding: const EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(
              PhosphorIconsBold.imageBroken,
              color: Colors.white70,
              size: 48,
            ),
            const SizedBox(height: 12),
            Text(
              l10n.docUploadPreviewFailed,
              textAlign: TextAlign.center,
              style: const TextStyle(color: Colors.white70),
            ),
            const SizedBox(height: 16),
            // Some formats (HEIC on older systems) cannot be drawn here but a
            // gallery app can show them.
            OutlinedButton(
              style: OutlinedButton.styleFrom(foregroundColor: Colors.white),
              onPressed: () =>
                  ref.read(documentOpenerProvider).open(widget.document),
              child: Text(l10n.docUploadView),
            ),
          ],
        ),
      ),
    );
    final tag = widget.heroTag;
    return tag == null ? image : Hero(tag: tag, child: image);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Scaffold(
      backgroundColor: Colors.black,
      appBar: AppBar(
        backgroundColor: Colors.black,
        foregroundColor: Colors.white,
        elevation: 0,
        title: Text(
          widget.document.name,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: const TextStyle(fontSize: 15),
        ),
      ),
      body: SafeArea(
        child: GestureDetector(
          onDoubleTapDown: (details) => _doubleTapAt = details.localPosition,
          onDoubleTap: _toggleZoom,
          child: InteractiveViewer(
            transformationController: _transform,
            minScale: 1,
            maxScale: DocumentPreviewScreen.maxScale,
            child: Center(child: _image(l10n)),
          ),
        ),
      ),
    );
  }
}
