import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../features/auth/auth.dart';
import '../../features/auth/login_screen.dart';
import '../../features/driver/delivery_screen.dart';
import '../../features/driver/home_screen.dart';
import '../../features/driver/simple_screens.dart';

final appRouterProvider = Provider(
  (ref) => GoRouter(
    initialLocation: '/',
    refreshListenable: _AuthRefresh(ref),
    redirect: (context, state) {
      final session = ref.read(authProvider).valueOrNull;
      final isLogin = state.matchedLocation == '/login';
      if (session == null && !isLogin) return '/login';
      if (session != null && isLogin) return '/';
      return null;
    },
    routes: [
      ShellRoute(
        builder: (context, state, child) => _Shell(child),
        routes: [
          GoRoute(path: '/', builder: (context, state) => const HomeScreen()),
          GoRoute(
            path: '/deliveries',
            builder: (context, state) => const SimpleScreen('Delivery History'),
          ),
          GoRoute(
            path: '/earnings',
            builder: (context, state) => const SimpleScreen('Earnings'),
          ),
          GoRoute(
            path: '/profile',
            builder: (context, state) => const ProfileScreen(),
          ),
        ],
      ),
      GoRoute(path: '/login', builder: (context, state) => const LoginScreen()),
      GoRoute(
        path: '/delivery',
        builder: (context, state) => const DeliveryScreen(),
      ),
      GoRoute(
        path: '/notifications',
        builder: (context, state) => const SimpleScreen('Notifications'),
      ),
    ],
  ),
);

class _AuthRefresh extends ChangeNotifier {
  _AuthRefresh(Ref ref) {
    ref.listen(authProvider, (previous, next) => notifyListeners());
  }
}

class _Shell extends StatelessWidget {
  const _Shell(this.child);
  final Widget child;
  @override
  Widget build(BuildContext context) {
    final paths = ['/', '/deliveries', '/earnings', '/profile'];
    var index = paths.indexOf(GoRouterState.of(context).matchedLocation);
    if (index < 0) index = 0;
    return Scaffold(
      body: child,
      bottomNavigationBar: NavigationBar(
        selectedIndex: index,
        onDestinationSelected: (value) => context.go(paths[value]),
        destinations: const [
          NavigationDestination(icon: Icon(Icons.home_outlined), label: 'Home'),
          NavigationDestination(
            icon: Icon(Icons.delivery_dining),
            label: 'Deliveries',
          ),
          NavigationDestination(
            icon: Icon(Icons.currency_rupee),
            label: 'Earnings',
          ),
          NavigationDestination(
            icon: Icon(Icons.person_outline),
            label: 'Profile',
          ),
        ],
      ),
    );
  }
}
