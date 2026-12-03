import '../../l10n/generated/app_localizations.dart';
import '../network/api_exception.dart';

/// Every screen error state should route through this rather than calling
/// `error.toString()` directly, so an [ApiException]'s localized `message`
/// is shown instead of a raw Dart exception string. When the server rejected
/// specific fields (400 VALIDATION_ERROR), those are appended so the user
/// knows exactly what to fix instead of just seeing "Validation failed".
String friendlyErrorMessage(Object error) {
  if (error is ApiException) {
    final fieldErrors = error.fieldErrors;
    if (fieldErrors != null && fieldErrors.isNotEmpty) {
      return '${error.message}\n${fieldErrors.values.join('\n')}';
    }
    return error.message;
  }
  return 'Something went wrong. Please try again.';
}

/// Like [friendlyErrorMessage], but maps the agent-led error codes to
/// localized copy instead of the server's message. Use it where an agent-led
/// error can surface (sending an interest or message, saving the profile).
String localizedErrorMessage(AppLocalizations l10n, Object error) {
  if (error is ApiException) {
    switch (error.errorCode) {
      case ApiErrorCodes.agentLedEngagement:
        return l10n.errorAgentLedEngagement;
      case ApiErrorCodes.personalDetailsLocked:
        return l10n.errorPersonalDetailsLocked;
      case ApiErrorCodes.contactInfoNotAllowed:
        return l10n.errorContactInfoNotAllowed;
    }
  }
  return friendlyErrorMessage(error);
}
