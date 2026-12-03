/// Never reached: callers check `kIsWeb` first, and on web the conditional
/// export in `form_post_launcher.dart` swaps in the real implementation.
void submitCheckoutFormWeb(
  String action,
  Map<String, String> fields,
  void Function(String message) onError,
) {
  throw UnsupportedError('Form-post checkout is only available on web');
}
