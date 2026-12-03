import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../auth/providers/auth_provider.dart';

/// The signed-in driver's id, as the offer sheet records its answers under it; null when signed out.
final offerDriverIdProvider = Provider<String?>(
  (ref) => ref.watch(authStateProvider.select((auth) => auth.driverId)),
);
