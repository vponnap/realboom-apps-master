import 'dart:async';

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:razorpay_flutter/razorpay_flutter.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../features/account/providers/account_controller.dart';
import '../../features/monetization/domain/monetization.dart';
import '../../features/profile/providers/my_profile_provider.dart';
import 'form_post_launcher.dart';
import 'razorpay_launcher.dart';

/// Where a checkout attempt ended up. Deliberately says nothing about whether
/// the *money* moved: only the server knows that, and it re-checks with the
/// gateway when the purchase is confirmed. [CheckoutOutcome.completed] means
/// "the customer got all the way through the gateway UI, go ahead and confirm".
///
/// [CheckoutOutcome.cancelled] and [CheckoutOutcome.failed] are kept apart
/// because they deserve different endings: a customer who closed the sheet is
/// still shopping and should stay on the store, while a payment the gateway
/// actually rejected has a transaction worth showing a receipt for.
enum CheckoutOutcome { completed, cancelled, unsupported, failed }

class CheckoutResult {
  const CheckoutResult(this.outcome, {this.message});

  const CheckoutResult.completed() : this(CheckoutOutcome.completed);

  final CheckoutOutcome outcome;

  /// User-facing reason, set for everything except [CheckoutOutcome.completed].
  final String? message;

  bool get shouldConfirm => outcome == CheckoutOutcome.completed;
}

/// What the gateway shows the customer on its own checkout screen. All
/// best-effort — a gateway prefill is a convenience, never a requirement, so a
/// missing profile or account load must not block a purchase.
class CheckoutCustomer {
  const CheckoutCustomer({this.name, this.email, this.phone});

  final String? name;
  final String? email;
  final String? phone;
}

final checkoutServiceProvider = Provider<CheckoutService>((ref) {
  return CheckoutService(ref);
});

/// The one place that knows how to finish a `PurchaseCheckoutResponse`,
/// shared by the credit-pack and subscription screens.
///
/// It drives the *gateway* leg only — opening the widget, the hosted page or
/// the form post — and never calls the purchase/confirm endpoints itself; the
/// feature controllers still own those (see `monetization_providers.dart`), so
/// this stays clear of the repository layer.
///
/// Branching is on [PurchaseCheckout.completionMode], never on `redirectUrl`
/// being null: a Razorpay widget checkout and the dev gateway's "nothing to
/// pay" both come back without a redirect url, and treating the former as the
/// latter confirms purchases the customer never paid for.
class CheckoutService {
  CheckoutService(this._ref);

  final Ref _ref;

  Future<CheckoutResult> run(
    BuildContext context, {
    required PurchaseCheckout checkout,
    required String description,
  }) async {
    switch (checkout.completionMode) {
      case CheckoutCompletionMode.autoConfirm:
        // Dev gateway: there is no payment step to run.
        return const CheckoutResult.completed();

      case CheckoutCompletionMode.clientSdk:
        return _runClientSdk(checkout, description);

      case CheckoutCompletionMode.redirect:
        return _runRedirect(context, checkout);

      case CheckoutCompletionMode.formPost:
        return _runFormPost(context, checkout);

      case CheckoutCompletionMode.unknown:
        return const CheckoutResult(
          CheckoutOutcome.unsupported,
          message:
              'This payment method needs a newer version of the app. '
              'Please update and try again.',
        );
    }
  }

  // ── CLIENT_SDK — Razorpay's own checkout widget ───────────────────────────

  Future<CheckoutResult> _runClientSdk(
    PurchaseCheckout checkout,
    String description,
  ) async {
    if (checkout.gatewayType != PaymentGatewayType.razorpay) {
      return const CheckoutResult(
        CheckoutOutcome.unsupported,
        message:
            'This payment method is not supported in the app yet. '
            'Please try again later.',
      );
    }

    final params = checkout.clientParams;
    final keyId = params?['keyId'];
    final orderId = params?['orderId'];
    if (params == null ||
        keyId == null ||
        keyId.isEmpty ||
        orderId == null ||
        orderId.isEmpty) {
      // The gateway is active but its publishable credentials aren't set
      // server-side — an ops problem, not something the customer can retry
      // their way out of.
      return const CheckoutResult(
        CheckoutOutcome.failed,
        message:
            'Payments are temporarily unavailable. Please try again later.',
      );
    }

    final customer = _customer();
    final options = <String, dynamic>{
      'key': keyId,
      'order_id': orderId,
      'amount': int.tryParse(params['amountInSubunits'] ?? '') ?? 0,
      'currency': params['currency'] ?? 'INR',
      'name': 'Pasupu Kumkuma Matrimony',
      'description': description,
      'prefill': {
        if (customer.name != null) 'name': customer.name,
        if (customer.email != null) 'email': customer.email,
        if (customer.phone != null) 'contact': customer.phone,
      },
      'theme': {'color': '#A31621'},
    };

    return kIsWeb ? _openRazorpayOnWeb(options) : _openRazorpayNative(options);
  }

  Future<CheckoutResult> _openRazorpayOnWeb(Map<String, dynamic> options) {
    final completer = Completer<CheckoutResult>();
    openRazorpayWeb(
      options,
      (_, _, _) {
        if (!completer.isCompleted) {
          completer.complete(const CheckoutResult.completed());
        }
      },
      (kind, message) {
        if (!completer.isCompleted) {
          completer.complete(
            CheckoutResult(
              kind == 'dismissed'
                  ? CheckoutOutcome.cancelled
                  : CheckoutOutcome.failed,
              message: message,
            ),
          );
        }
      },
    );
    return completer.future;
  }

  Future<CheckoutResult> _openRazorpayNative(Map<String, dynamic> options) {
    final razorpay = Razorpay();
    final completer = Completer<CheckoutResult>();

    void finish(CheckoutResult result) {
      if (!completer.isCompleted) completer.complete(result);
    }

    razorpay.on(
      Razorpay.EVENT_PAYMENT_SUCCESS,
      (_) => finish(const CheckoutResult.completed()),
    );
    razorpay.on(Razorpay.EVENT_PAYMENT_ERROR, (PaymentFailureResponse r) {
      // Razorpay reports a closed sheet through the same error channel as a
      // declined card; only the code tells them apart.
      final dismissed = r.code == Razorpay.PAYMENT_CANCELLED;
      finish(
        CheckoutResult(
          dismissed ? CheckoutOutcome.cancelled : CheckoutOutcome.failed,
          message:
              r.message ??
              (dismissed ? 'Payment cancelled.' : 'Payment failed.'),
        ),
      );
    });
    // An external-wallet hand-off leaves the app without ever reporting back,
    // so treat it as "we don't know" rather than as a completed payment.
    razorpay.on(
      Razorpay.EVENT_EXTERNAL_WALLET,
      (_) => finish(
        const CheckoutResult(
          CheckoutOutcome.cancelled,
          message: 'Payment was not completed in the app.',
        ),
      ),
    );

    try {
      razorpay.open(options);
    } catch (_) {
      finish(
        const CheckoutResult(
          CheckoutOutcome.failed,
          message: 'Could not open the payment window.',
        ),
      );
    }

    // `clear()` drops the listeners, so it can only run once a result is in.
    return completer.future.whenComplete(razorpay.clear);
  }

  // ── REDIRECT — a hosted checkout page (Toucan) ────────────────────────────

  Future<CheckoutResult> _runRedirect(
    BuildContext context,
    PurchaseCheckout checkout,
  ) async {
    final url = checkout.redirectUrl;
    if (url == null || url.isEmpty) {
      return const CheckoutResult(
        CheckoutOutcome.failed,
        message:
            'Payments are temporarily unavailable. Please try again later.',
      );
    }

    final launched = await launchUrl(
      Uri.parse(url),
      mode: LaunchMode.externalApplication,
      webOnlyWindowName: '_blank',
    );
    if (!launched) {
      return const CheckoutResult(
        CheckoutOutcome.failed,
        message: 'Could not open the payment page.',
      );
    }
    if (!context.mounted) {
      return const CheckoutResult(CheckoutOutcome.cancelled);
    }
    return _awaitReturnFromGateway(context);
  }

  // ── FORM_POST — an auto-submitted checkout form (PayU) ────────────────────

  Future<CheckoutResult> _runFormPost(
    BuildContext context,
    PurchaseCheckout checkout,
  ) async {
    final action = checkout.redirectUrl;
    final fields = checkout.formFields;
    if (action == null || action.isEmpty || fields == null || fields.isEmpty) {
      return const CheckoutResult(
        CheckoutOutcome.failed,
        message:
            'Payments are temporarily unavailable. Please try again later.',
      );
    }
    if (!kIsWeb) {
      // This gateway wants the fields POSTed, which needs an in-app WebView —
      // `url_launcher` can only ever issue a GET. Say so plainly instead of
      // opening a page the gateway will reject.
      return const CheckoutResult(
        CheckoutOutcome.unsupported,
        message:
            'This payment method is only available on the web version right '
            'now. Please complete your purchase there.',
      );
    }

    String? error;
    submitCheckoutFormWeb(action, fields, (message) => error = message);
    if (error != null) {
      return CheckoutResult(CheckoutOutcome.failed, message: error);
    }
    if (!context.mounted) {
      return const CheckoutResult(CheckoutOutcome.cancelled);
    }
    return _awaitReturnFromGateway(context);
  }

  // ── shared ────────────────────────────────────────────────────────────────

  /// Redirect and form-post checkouts finish in a browser tab this app can't
  /// observe — there's no deep-link return handler wired up — so the customer
  /// tells us when they're back. Confirming is still safe: the server re-checks
  /// the real payment status with the gateway before granting anything.
  Future<CheckoutResult> _awaitReturnFromGateway(BuildContext context) async {
    final confirmed = await showDialog<bool>(
      context: context,
      barrierDismissible: false,
      builder: (context) => AlertDialog(
        title: const Text('Finish payment?'),
        content: const Text(
          "Once you've completed payment in the browser, tap Confirm.",
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Confirm'),
          ),
        ],
      ),
    );
    return confirmed == true
        ? const CheckoutResult.completed()
        : const CheckoutResult(CheckoutOutcome.cancelled);
  }

  /// Prefill from whatever is already loaded — `.value` on purpose, so a cold
  /// cache costs an empty prefill rather than a network round-trip in the
  /// middle of a payment.
  CheckoutCustomer _customer() {
    final profile = _ref.read(myProfileControllerProvider).value;
    final account = _ref.read(accountSelfProvider).value;
    return CheckoutCustomer(
      name: profile?.fullName,
      email: account?.email,
      phone: account?.phoneNumber,
    );
  }
}
