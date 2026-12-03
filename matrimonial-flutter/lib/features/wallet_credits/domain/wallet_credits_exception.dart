/// Why a credits call failed, as the UI needs to tell it apart.
enum WalletCreditsFailure {
  /// 502/503/504, `DOWNSTREAM_UNAVAILABLE`, timeout or no connection: retryable.
  unavailable,

  /// 404 / `NOT_FOUND` (e.g. a journal that is not the caller's).
  notFound,

  /// 403 / `FORBIDDEN` (the caller lacks the WALLET_SELF_* privilege).
  forbidden,

  /// 401 after the token refresh already failed.
  unauthorized,

  /// A response that does not match the contract.
  invalidResponse,

  /// Any other failure (validation, unexpected status).
  other,
}

/// Typed failure thrown by `WalletCreditsRepository`.
class WalletCreditsException implements Exception {
  const WalletCreditsException(
    this.failure, {
    this.errorCode,
    this.message,
    this.statusCode,
  });

  final WalletCreditsFailure failure;

  /// Contract error code from the envelope, when the service sent one.
  final String? errorCode;

  /// Server message, for logs only (UI shows its own copy).
  final String? message;

  final int? statusCode;

  bool get isUnavailable => failure == WalletCreditsFailure.unavailable;

  @override
  String toString() =>
      'WalletCreditsException($failure, errorCode: $errorCode, status: $statusCode, message: $message)';
}
