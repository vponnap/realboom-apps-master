import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/network/api_exception.dart';
import '../../../../core/router/route_names.dart';
import '../../../../l10n/generated/app_localizations.dart';

/// True when the server refused a paid matrimony action (extra interest,
/// contact reveal, profile boost) because the RealBoom wallet is short.
bool isInsufficientCredits(Object? error) =>
    error is ApiException &&
    error.errorCode == ApiErrorCodes.insufficientCredits;

/// Tells the customer their RealBoom wallet is short and offers the credits
/// screen. Credits cannot be bought in-app; an agent adds them.
void showInsufficientCreditsSnackBar(BuildContext context) {
  final l10n = AppLocalizations.of(context);
  final messenger = ScaffoldMessenger.of(context);
  messenger
    ..hideCurrentSnackBar()
    ..showSnackBar(
      SnackBar(
        content: Text(l10n.insufficientCreditsMessage),
        action: SnackBarAction(
          label: l10n.walletCreditsViewDetails,
          onPressed: () => context.push(RouteNames.walletCredits),
        ),
      ),
    );
}
