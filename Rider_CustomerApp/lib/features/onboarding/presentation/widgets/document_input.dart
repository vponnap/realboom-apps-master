import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../core/theme/app_theme.dart';
import 'document_cropper_page.dart';
import 'document_preview.dart';

/// A DOCUMENT field. Picking a photo opens the crop screen, then uploads the result straight away:
/// the onboarding service files it in the document service (DMS) and returns the DMS document id,
/// which becomes this field's answer. Once uploaded, the photo shows as a thumbnail that opens
/// full screen, and can be re-cropped or replaced.
class DocumentInput extends StatefulWidget {
  const DocumentInput({
    super.key,
    required this.label,
    required this.error,
    required this.value,
    required this.onChanged,
    required this.upload,
  });

  final String label;
  final String? error;
  final String? value;
  final ValueChanged<dynamic> onChanged;
  final Future<String> Function(Uint8List bytes, String fileName) upload;

  @override
  State<DocumentInput> createState() => _DocumentInputState();
}

class _DocumentInputState extends State<DocumentInput> {
  bool _uploading = false;
  String? _fileName;
  Uint8List? _bytes;
  String? _uploadError;

  Future<void> _pick() async {
    if (_uploading) return;
    final picked = await ImagePicker().pickImage(source: ImageSource.gallery, imageQuality: 85);
    if (picked == null) return;
    final bytes = await picked.readAsBytes();
    if (!mounted) return;
    await _cropAndUpload(bytes, picked.name);
  }

  /// Re-opens the crop screen on the photo already chosen, then uploads the new version.
  Future<void> _recrop() async {
    final bytes = _bytes;
    if (_uploading || bytes == null) return;
    await _cropAndUpload(bytes, _fileName ?? 'document.png');
  }

  Future<void> _cropAndUpload(Uint8List bytes, String fileName) async {
    final result = await Navigator.of(context).push<CroppedDocument>(
      MaterialPageRoute(
        fullscreenDialog: true,
        builder: (_) => DocumentCropperPage(image: bytes, title: widget.label),
      ),
    );
    if (result == null || !mounted) return;
    // A crop is re-encoded as PNG, so its file name must say so (the server reads the type from it).
    final name = result.cropped ? '${_baseName(fileName)}.png' : fileName;
    setState(() {
      _uploading = true;
      _uploadError = null;
    });
    try {
      final documentId = await widget.upload(result.bytes, name);
      if (!mounted) return;
      setState(() {
        _fileName = name;
        _bytes = result.bytes;
      });
      widget.onChanged(documentId);
    } catch (e) {
      if (!mounted) return;
      setState(() => _uploadError = e.toString().replaceFirst('Exception: ', ''));
    } finally {
      if (mounted) setState(() => _uploading = false);
    }
  }

  static String _baseName(String fileName) {
    final dot = fileName.lastIndexOf('.');
    return dot > 0 ? fileName.substring(0, dot) : fileName;
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final hasFile = widget.value != null && widget.value!.isNotEmpty;
    final bytes = _bytes;
    final text = _uploading
        ? 'Uploading…'
        : hasFile
            ? (_fileName ?? 'Uploaded')
            : 'Choose file';
    return InkWell(
      onTap: _pick,
      child: InputDecorator(
        decoration: InputDecoration(labelText: widget.label, errorText: _uploadError ?? widget.error),
        child: Row(
          children: [
            if (_uploading)
              const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
            else if (hasFile && bytes != null)
              GestureDetector(
                onTap: () => showDocumentPreview(context, bytes: bytes, title: widget.label),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(6),
                  child: Image.memory(bytes, width: 40, height: 40, fit: BoxFit.cover),
                ),
              )
            else
              Icon(
                hasFile ? Icons.check_circle_rounded : Icons.upload_file_rounded,
                color: hasFile ? palette.primary : palette.textSecondary,
                size: 18,
              ),
            const SizedBox(width: 8),
            Expanded(child: Text(text, maxLines: 2, overflow: TextOverflow.ellipsis)),
            if (hasFile && bytes != null && !_uploading) ...[
              IconButton(
                icon: const Icon(Icons.visibility_outlined, size: 20),
                tooltip: 'View',
                visualDensity: VisualDensity.compact,
                onPressed: () => showDocumentPreview(context, bytes: bytes, title: widget.label),
              ),
              IconButton(
                icon: const Icon(Icons.crop_rounded, size: 20),
                tooltip: 'Crop',
                visualDensity: VisualDensity.compact,
                onPressed: _recrop,
              ),
            ],
          ],
        ),
      ),
    );
  }
}
