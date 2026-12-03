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
  void Function(String message) onError,
) {
  final optionsJson = jsonEncode(options);

  void successFn(JSAny? payId, JSAny? orderId, JSAny? sig) {
    onSuccess(
      payId?.dartify()?.toString() ?? '',
      orderId?.dartify()?.toString() ?? '',
      sig?.dartify()?.toString() ?? '',
    );
  }

  void errorFn(JSAny? code, JSAny? msg) {
    onError(msg?.dartify()?.toString() ?? 'Payment failed or cancelled');
  }

  _jsOpenRazorpay(optionsJson.toJS, successFn.toJS, errorFn.toJS);
}
