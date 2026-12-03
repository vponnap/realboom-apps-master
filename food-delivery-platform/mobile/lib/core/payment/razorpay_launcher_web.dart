import 'dart:convert';
import 'dart:js_interop';

@JS('_openRazorpay')
external void _jsOpenRazorpay(
  JSString optionsJson,
  JSFunction onSuccess,
  JSFunction onError,
);

void openRazorpayWeb(
  Map<String, dynamic> options,
  void Function(String paymentId, String orderId, String signature) onSuccess,
  void Function(String kind, String message) onError,
) {
  void success(JSAny? paymentId, JSAny? orderId, JSAny? signature) {
    onSuccess(
      paymentId?.dartify()?.toString() ?? '',
      orderId?.dartify()?.toString() ?? '',
      signature?.dartify()?.toString() ?? '',
    );
  }

  void failure(JSAny? kind, JSAny? message) {
    onError(
      kind?.dartify()?.toString() ?? 'failed',
      message?.dartify()?.toString() ?? 'Payment failed.',
    );
  }

  _jsOpenRazorpay(jsonEncode(options).toJS, success.toJS, failure.toJS);
}
