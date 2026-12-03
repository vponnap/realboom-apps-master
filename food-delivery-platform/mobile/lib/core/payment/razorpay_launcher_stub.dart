void openRazorpayWeb(
  Map<String, dynamic> options,
  void Function(String paymentId, String orderId, String signature) onSuccess,
  void Function(String kind, String message) onError,
) {
  throw UnsupportedError('Razorpay web checkout is only available on web');
}
