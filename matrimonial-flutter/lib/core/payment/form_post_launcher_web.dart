import 'dart:convert';
import 'dart:js_interop';

/// Defined by the inline script in `web/index.html`.
@JS('_postCheckoutForm')
external JSString? _jsPostCheckoutForm(JSString action, JSString fieldsJson);

/// POSTs [fields] to [action] in a new tab. Returns via [onError] rather than
/// throwing when the browser blocks the popup — that's the common failure here,
/// since the purchase round-trip happens before this call and the click's
/// user-gesture window has usually closed by then.
void submitCheckoutFormWeb(
  String action,
  Map<String, String> fields,
  void Function(String message) onError,
) {
  final error = _jsPostCheckoutForm(action.toJS, jsonEncode(fields).toJS);
  final message = error?.toDart;
  if (message != null && message.isNotEmpty) {
    onError(message);
  }
}
