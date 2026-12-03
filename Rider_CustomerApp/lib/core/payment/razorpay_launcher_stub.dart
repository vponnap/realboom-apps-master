void openRazorpayWeb(
  Map<String, dynamic> options,
  void Function(String paymentId, String orderId, String signature) onSuccess,
  void Function(String message) onError,
) {
  throw UnsupportedError('Web Razorpay is only supported on web platform');
}
