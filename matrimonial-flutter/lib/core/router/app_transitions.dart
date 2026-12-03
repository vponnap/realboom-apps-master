import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

/// Fade + a short upward drift — the app's one "push a new screen"
/// transition, applied via `pageBuilder` instead of GoRouter's plain
/// `builder` so screen-to-screen navigation reads as a deliberate motion
/// choice rather than falling back to each platform's stock default.
CustomTransitionPage<void> fadeSlidePage({
  required GoRouterState state,
  required Widget child,
}) {
  return CustomTransitionPage<void>(
    key: state.pageKey,
    child: child,
    transitionDuration: const Duration(milliseconds: 320),
    reverseTransitionDuration: const Duration(milliseconds: 220),
    transitionsBuilder: (context, animation, secondaryAnimation, child) {
      final curved = CurvedAnimation(
        parent: animation,
        curve: Curves.easeOutCubic,
      );
      return FadeTransition(
        opacity: curved,
        child: SlideTransition(
          position: Tween<Offset>(
            begin: const Offset(0, 0.04),
            end: Offset.zero,
          ).animate(curved),
          child: child,
        ),
      );
    },
  );
}

/// A quicker cross-fade for the bottom-nav tab bar's own pages, where the
/// directional slide of [fadeSlidePage] would misleadingly suggest a
/// hierarchy push/pop between lateral, equally-ranked destinations.
CustomTransitionPage<void> fadeTabPage({
  required GoRouterState state,
  required Widget child,
}) {
  return CustomTransitionPage<void>(
    key: state.pageKey,
    child: child,
    transitionDuration: const Duration(milliseconds: 180),
    reverseTransitionDuration: const Duration(milliseconds: 180),
    transitionsBuilder: (context, animation, secondaryAnimation, child) =>
        FadeTransition(opacity: animation, child: child),
  );
}
