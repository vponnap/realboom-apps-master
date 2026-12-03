/// Never reached: [openRazorpayWeb] is only called behind a `kIsWeb` check,
/// and on web the conditional export in `razorpay_launcher.dart` swaps this
/// file out for `razorpay_launcher_web.dart`.
void openRazorpayWeb(
  Map<String, dynamic> options,
  void Function(String paymentId, String orderId, String signature) onSuccess,
  void Function(String kind, String message) onError,
) {
  throw UnsupportedError('Razorpay web checkout is only available on web');
}
