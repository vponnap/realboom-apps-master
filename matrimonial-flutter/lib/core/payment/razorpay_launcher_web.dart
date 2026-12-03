import 'dart:convert';
import 'dart:js_interop';

/// Defined by the inline script in `web/index.html`, which is also where
/// Razorpay's `checkout.js` is loaded from. Kept as a hand-written JS shim
/// rather than interop bindings over the whole Razorpay object so the widget's
/// callback wiring (handler / modal.ondismiss / payment.failed) lives in one
/// readable place.
@JS('_openRazorpay')
external void _jsOpenRazorpay(
  JSString optionsJson,
  JSFunction onSuccess,
  JSFunction onError,
);

/// [onError]'s `kind` is `'dismissed'` (customer closed the sheet) or
/// `'failed'` (the gateway rejected the payment) — see the shim in
/// `web/index.html`.
void openRazorpayWeb(
  Map<String, dynamic> options,
  void Function(String paymentId, String orderId, String signature) onSuccess,
  void Function(String kind, String message) onError,
) {
  void successFn(JSAny? paymentId, JSAny? orderId, JSAny? signature) {
    onSuccess(
      paymentId?.dartify()?.toString() ?? '',
      orderId?.dartify()?.toString() ?? '',
      signature?.dartify()?.toString() ?? '',
    );
  }

  void errorFn(JSAny? kind, JSAny? message) {
    onError(
      kind?.dartify()?.toString() ?? 'failed',
      message?.dartify()?.toString() ?? 'Payment failed or cancelled.',
    );
  }

  _jsOpenRazorpay(jsonEncode(options).toJS, successFn.toJS, errorFn.toJS);
}
