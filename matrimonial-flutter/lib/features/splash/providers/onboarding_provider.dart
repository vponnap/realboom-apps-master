import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:shared_preferences/shared_preferences.dart';

part 'onboarding_provider.g.dart';

const _onboardingSeenKey = 'onboarding_seen';

@riverpod
class OnboardingSeen extends _$OnboardingSeen {
  @override
  Future<bool> build() async {
    final preferences = await SharedPreferences.getInstance();
    return preferences.getBool(_onboardingSeenKey) ?? false;
  }

  Future<void> markSeen() async {
    final preferences = await SharedPreferences.getInstance();
    await preferences.setBool(_onboardingSeenKey, true);
    state = const AsyncData(true);
  }
}

/// Guarantees the splash screen's brand animation is on screen for a
/// minimum, deliberate duration rather than flashing by as soon as the
/// auth/onboarding checks resolve (which can complete in well under a
/// second) — the router's redirect treats this as "still loading" too.
@riverpod
Future<void> splashMinDuration(Ref ref) {
  return Future<void>.delayed(const Duration(milliseconds: 2200));
}
