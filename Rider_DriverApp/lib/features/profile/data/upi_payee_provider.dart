import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../auth/providers/auth_provider.dart';
import 'payout_account_repository.dart';

/// Who a cash ride's UPI QR code pays: the signed-in driver's own UPI id and the name shown in the rider's app.
class UpiPayee {
  const UpiPayee({required this.upiId, required this.name});

  final String upiId;
  final String name;
}

/// Reads the driver's UPI id from the payout account. Null when none is set, the driver is not known, or the lookup
/// fails (offline): the trip summary then offers cash only, so a failure never blocks collecting the fare.
final upiPayeeProvider = FutureProvider.autoDispose<UpiPayee?>((ref) async {
  try {
    final auth = ref.read(authStateProvider);
    final driverId = auth.driverId;
    if (driverId == null || driverId.isEmpty) return null;
    final account = await ref.read(payoutAccountRepositoryProvider).fetch(driverId);
    final upiId = account?.upiId;
    if (account == null || upiId == null || upiId.isEmpty) return null;
    final profileName = auth.user?.name?.trim() ?? '';
    return UpiPayee(upiId: upiId, name: profileName.isNotEmpty ? profileName : account.accountHolderName);
  } catch (_) {
    return null;
  }
});
