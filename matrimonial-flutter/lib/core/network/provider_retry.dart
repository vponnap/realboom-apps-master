import 'api_exception.dart';

/// How many times a failed provider is retried before its error is shown.
const int kProviderMaxRetries = 3;

/// First retry delay; doubles each time (500 ms, 1 s, 2 s).
const Duration kProviderRetryBaseDelay = Duration(milliseconds: 500);

/// The one retry policy for every Riverpod provider (`ProviderScope.retry`).
///
/// Riverpod 3 retries any failed provider up to ten times by default. That is
/// right for a dropped connection but wrong for an answer the server will keep
/// giving: a 403 on the wallet was repeated hundreds of times across the home
/// and credits screens. A 4xx reply (except "request timeout" and "too many
/// requests") is final, so it is not retried; connection failures and 5xx are,
/// a few times with a growing delay.
Duration? providerRetry(int retryCount, Object error) {
  if (retryCount >= kProviderMaxRetries) return null;
  if (error is ApiException && _isFinalClientError(error.status)) return null;
  return kProviderRetryBaseDelay * (1 << retryCount);
}

bool _isFinalClientError(int status) =>
    status >= 400 && status < 500 && status != 408 && status != 429;
