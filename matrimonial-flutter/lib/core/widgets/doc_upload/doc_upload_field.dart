import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../l10n/generated/app_localizations.dart';
import '../../theme/app_theme.dart';
import 'doc_upload_rules.dart';
import 'document_opener.dart';
import 'document_picker.dart';
import 'document_preview_screen.dart';
import 'picked_document.dart';

/// A reusable "attach a document" control, the Flutter counterpart of the Angular
/// library's `rou-doc-upload`. It is controlled: the screen owns [value] and
/// stores whatever [onChanged] reports.
///
/// - Empty, it is a tap target that offers the camera, the gallery and the
///   device's files (only the [sources] given).
/// - A file is checked on the device first ([rules]: type and size); a refusal
///   is shown under the box and reported to [onRejected].
/// - Once chosen it shows a thumbnail (or an icon for a PDF / Word file), the name
///   and size, and **View**, **Replace** and **Remove**.
/// - **View** opens a photo full screen so the whole picture can be reviewed
///   (pinch and double-tap to zoom), and sends a PDF or Word file to the app the
///   device uses for it.
///
/// It does not upload anything: the file is handed back in memory and the screen
/// decides what to do with it.
class DocUploadField extends ConsumerStatefulWidget {
  const DocUploadField({
    super.key,
    required this.label,
    required this.value,
    required this.onChanged,
    this.rules = DocUploadRules.standard,
    this.sources = const [
      DocumentSource.camera,
      DocumentSource.gallery,
      DocumentSource.files,
    ],
    this.hint,
    this.errorText,
    this.required = false,
    this.enabled = true,
    this.removable = true,
    this.onRejected,
  });

  final String label;
  final PickedDocument? value;
  final ValueChanged<PickedDocument?> onChanged;
  final DocUploadRules rules;
  final List<DocumentSource> sources;

  /// Replaces the default "PDF, JPG, PNG up to 10 MB" line.
  final String? hint;

  /// An error the screen wants shown (for example "required" on submit).
  final String? errorText;
  final bool required;
  final bool enabled;

  /// False hides **Remove** (a document that must stay once given).
  final bool removable;
  final ValueChanged<DocumentRejection>? onRejected;

  @override
  ConsumerState<DocUploadField> createState() => _DocUploadFieldState();
}

class _DocUploadFieldState extends ConsumerState<DocUploadField> {
  bool _busy = false;
  String? _message;

  bool get _hasValue => widget.value != null;

  Future<DocumentSource?> _askSource() async {
    final sources = widget.sources;
    if (sources.length == 1) return sources.first;
    final l10n = AppLocalizations.of(context);
    return showModalBottomSheet<DocumentSource>(
      context: context,
      showDragHandle: true,
      backgroundColor: context.palette.card,
      builder: (sheetContext) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (final source in sources)
              ListTile(
                leading: Icon(switch (source) {
                  DocumentSource.camera => PhosphorIconsBold.camera,
                  DocumentSource.gallery => PhosphorIconsBold.image,
                  DocumentSource.files => PhosphorIconsBold.fileText,
                }),
                title: Text(switch (source) {
                  DocumentSource.camera => l10n.docUploadSourceCamera,
                  DocumentSource.gallery => l10n.docUploadSourceGallery,
                  DocumentSource.files => l10n.docUploadSourceFiles,
                }),
                onTap: () => Navigator.pop(sheetContext, source),
              ),
          ],
        ),
      ),
    );
  }

  String _rejectionText(AppLocalizations l10n, DocumentRejection reason) =>
      switch (reason) {
        DocumentRejection.empty => l10n.docUploadRejectedEmpty,
        DocumentRejection.tooLarge => l10n.docUploadRejectedTooLarge(
          widget.rules.maxSizeMb,
        ),
        DocumentRejection.unsupportedType => l10n.docUploadRejectedType(
          widget.rules.typesLabel,
        ),
      };

  Future<void> _choose() async {
    if (!widget.enabled || _busy) return;
    final source = await _askSource();
    if (source == null || !mounted) return;
    final l10n = AppLocalizations.of(context);

    setState(() {
      _busy = true;
      _message = null;
    });
    try {
      final picked = await ref
          .read(documentPickerProvider)
          .pick(source, widget.rules);
      if (!mounted) return;
      if (picked == null) {
        setState(() => _busy = false);
        return;
      }
      final rejection = widget.rules.check(picked);
      if (rejection != null) {
        setState(() {
          _busy = false;
          _message = _rejectionText(l10n, rejection);
        });
        widget.onRejected?.call(rejection);
        return;
      }
      setState(() => _busy = false);
      widget.onChanged(picked);
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _message = l10n.docUploadPickFailed;
      });
    }
  }

  Future<void> _view() async {
    final document = widget.value;
    if (document == null) return;
    setState(() => _message = null);
    if (document.isImage) {
      await showDocumentPreview(context, document, heroTag: _heroTag(document));
      return;
    }
    final outcome = await ref.read(documentOpenerProvider).open(document);
    if (!mounted) return;
    final l10n = AppLocalizations.of(context);
    switch (outcome) {
      case OpenOutcome.opened:
        break;
      case OpenOutcome.noApp:
        setState(() => _message = l10n.docUploadOpenNoApp);
      case OpenOutcome.failed:
        setState(() => _message = l10n.docUploadOpenFailed);
    }
  }

  Object _heroTag(PickedDocument document) =>
      'doc-upload-${identityHashCode(document)}';

  void _remove() {
    setState(() => _message = null);
    widget.onChanged(null);
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final error = _message ?? widget.errorText;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text.rich(
          TextSpan(
            text: widget.label,
            children: [
              if (widget.required)
                TextSpan(
                  text: ' *',
                  style: TextStyle(color: palette.error),
                ),
            ],
          ),
          style: Theme.of(context).textTheme.bodyMedium?.copyWith(
            color: palette.textSecondary,
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 8),
        if (_hasValue)
          _FilledTile(
            document: widget.value!,
            heroTag: _heroTag(widget.value!),
            enabled: widget.enabled && !_busy,
            removable: widget.removable,
            onView: _view,
            onReplace: _choose,
            onRemove: _remove,
          )
        else
          _EmptyTile(
            busy: _busy,
            enabled: widget.enabled,
            hasError: error != null,
            prompt: l10n.docUploadAddPrompt,
            hint:
                widget.hint ??
                l10n.docUploadHint(
                  widget.rules.typesLabel,
                  widget.rules.maxSizeMb,
                ),
            onTap: _choose,
          ),
        if (error != null) ...[
          const SizedBox(height: 6),
          Text(error, style: TextStyle(color: palette.error, fontSize: 12.5)),
        ],
      ],
    );
  }
}

class _EmptyTile extends StatelessWidget {
  const _EmptyTile({
    required this.busy,
    required this.enabled,
    required this.hasError,
    required this.prompt,
    required this.hint,
    required this.onTap,
  });

  final bool busy;
  final bool enabled;
  final bool hasError;
  final String prompt;
  final String hint;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: palette.card,
      borderRadius: BorderRadius.circular(16),
      child: InkWell(
        borderRadius: BorderRadius.circular(16),
        onTap: enabled && !busy ? onTap : null,
        child: Container(
          width: double.infinity,
          padding: const EdgeInsets.symmetric(vertical: 22, horizontal: 16),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(16),
            border: Border.all(
              color: hasError ? palette.error : palette.border,
              width: hasError ? 1.4 : 1,
            ),
          ),
          child: Column(
            children: [
              busy
                  ? const SizedBox(
                      height: 28,
                      width: 28,
                      child: CircularProgressIndicator(strokeWidth: 2.4),
                    )
                  : Icon(
                      PhosphorIconsBold.uploadSimple,
                      size: 28,
                      color: enabled ? palette.kumkum : palette.textMuted,
                    ),
              const SizedBox(height: 8),
              Text(
                prompt,
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                  color: palette.textPrimary,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                hint,
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.textMuted, fontSize: 12.5),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _FilledTile extends StatelessWidget {
  const _FilledTile({
    required this.document,
    required this.heroTag,
    required this.enabled,
    required this.removable,
    required this.onView,
    required this.onReplace,
    required this.onRemove,
  });

  final PickedDocument document;
  final Object heroTag;
  final bool enabled;
  final bool removable;
  final VoidCallback onView;
  final VoidCallback onReplace;
  final VoidCallback onRemove;

  static const double thumbnail = 60;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final type = document.extension.isEmpty
        ? ''
        : ' · ${document.extension.toUpperCase()}';

    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              // Tapping the thumbnail is the quickest way to look at the file.
              InkWell(
                borderRadius: BorderRadius.circular(12),
                onTap: onView,
                child: _Thumbnail(document: document, heroTag: heroTag),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      document.name,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        fontWeight: FontWeight.w700,
                        color: palette.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      '${formatDocumentSize(document.sizeBytes)}$type',
                      style: TextStyle(
                        color: palette.textMuted,
                        fontSize: 12.5,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 4,
            children: [
              TextButton.icon(
                onPressed: onView,
                icon: const Icon(PhosphorIconsBold.eye, size: 18),
                label: Text(l10n.docUploadView),
              ),
              if (enabled) ...[
                TextButton.icon(
                  onPressed: onReplace,
                  icon: const Icon(PhosphorIconsBold.arrowsClockwise, size: 18),
                  label: Text(l10n.docUploadReplace),
                ),
                if (removable)
                  TextButton.icon(
                    style: TextButton.styleFrom(foregroundColor: palette.error),
                    onPressed: onRemove,
                    icon: const Icon(PhosphorIconsBold.trash, size: 18),
                    label: Text(l10n.docUploadRemove),
                  ),
              ],
            ],
          ),
        ],
      ),
    );
  }
}

class _Thumbnail extends StatelessWidget {
  const _Thumbnail({required this.document, required this.heroTag});

  final PickedDocument document;
  final Object heroTag;

  @override
  Widget build(BuildContext context) {
    const size = _FilledTile.thumbnail;
    final radius = BorderRadius.circular(12);
    if (document.isImage) {
      return Hero(
        tag: heroTag,
        child: ClipRRect(
          borderRadius: radius,
          child: Image.memory(
            document.bytes,
            width: size,
            height: size,
            fit: BoxFit.cover,
            // Decoded at thumbnail size, not full size.
            cacheWidth: (size * 3).round(),
            errorBuilder: (_, _, _) => _iconBox(
              PhosphorIconsBold.image,
              const Color(0xFF8F6FD6),
              radius,
            ),
          ),
        ),
      );
    }
    final (icon, color) = switch (document.kind) {
      DocumentKind.pdf => (PhosphorIconsBold.filePdf, const Color(0xFFC0392B)),
      DocumentKind.word => (PhosphorIconsBold.fileDoc, const Color(0xFF2B6CB0)),
      DocumentKind.spreadsheet => (
        PhosphorIconsBold.fileXls,
        const Color(0xFF2F855A),
      ),
      DocumentKind.text => (
        PhosphorIconsBold.fileText,
        const Color(0xFF5A6472),
      ),
      _ => (PhosphorIconsBold.file, const Color(0xFF5A6472)),
    };
    return _iconBox(icon, color, radius);
  }

  Widget _iconBox(IconData icon, Color color, BorderRadius radius) => Container(
    width: _FilledTile.thumbnail,
    height: _FilledTile.thumbnail,
    decoration: BoxDecoration(
      color: color.withValues(alpha: 0.12),
      borderRadius: radius,
    ),
    child: Icon(icon, color: color, size: 30),
  );
}
