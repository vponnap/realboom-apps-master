import 'dart:typed_data';

import 'package:crop_your_image/crop_your_image.dart';
import 'package:flutter/material.dart';

/// What the crop screen hands back: the bytes to upload and whether the user actually cropped them.
class CroppedDocument {
  const CroppedDocument(this.bytes, {required this.cropped});

  final Uint8List bytes;
  final bool cropped;
}

/// Full-screen crop of a picked document photo. Pops a [CroppedDocument], or null when cancelled.
/// "Use original" skips the crop; the crop box is free-form so any document shape fits.
class DocumentCropperPage extends StatefulWidget {
  const DocumentCropperPage({super.key, required this.image, required this.title});

  final Uint8List image;
  final String title;

  @override
  State<DocumentCropperPage> createState() => _DocumentCropperPageState();
}

class _DocumentCropperPageState extends State<DocumentCropperPage> {
  final _controller = CropController();
  bool _cropping = false;

  void _onCropped(CropResult result) {
    if (!mounted) return;
    switch (result) {
      case CropSuccess(:final croppedImage):
        Navigator.of(context).pop(CroppedDocument(croppedImage, cropped: true));
      case CropFailure():
        setState(() => _cropping = false);
        ScaffoldMessenger.of(context)
          ..hideCurrentSnackBar()
          ..showSnackBar(const SnackBar(content: Text('Could not crop this image. Try again or use the original.')));
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text('Crop ${widget.title}'),
        leading: IconButton(
          icon: const Icon(Icons.close_rounded),
          tooltip: 'Cancel',
          onPressed: _cropping ? null : () => Navigator.of(context).pop(),
        ),
      ),
      body: SafeArea(
        child: Column(
          children: [
            Expanded(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Crop(
                  image: widget.image,
                  controller: _controller,
                  onCropped: _onCropped,
                  baseColor: Colors.black,
                  maskColor: Colors.black54,
                  interactive: true,
                ),
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 4, 16, 16),
              child: Row(
                children: [
                  Expanded(
                    child: OutlinedButton(
                      onPressed: _cropping
                          ? null
                          : () => Navigator.of(context).pop(CroppedDocument(widget.image, cropped: false)),
                      child: const Text('Use original'),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: _cropping
                          ? null
                          : () {
                              setState(() => _cropping = true);
                              _controller.crop();
                            },
                      icon: _cropping
                          ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                          : const Icon(Icons.crop_rounded),
                      label: const Text('Crop & use'),
                    ),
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
