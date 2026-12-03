import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../auth/auth.dart';

class SimpleScreen extends StatelessWidget {
  const SimpleScreen(this.title, {super.key});
  final String title;
  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(title)),
    body: Center(
      child: Text(
        '$title\nComing from the shared backend',
        textAlign: TextAlign.center,
      ),
    ),
  );
}

class ProfileScreen extends ConsumerWidget {
  const ProfileScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) => Scaffold(
    appBar: AppBar(title: const Text('Profile')),
    body: ListView(
      padding: const EdgeInsets.all(16),
      children: [
        const CircleAvatar(radius: 44, child: Icon(Icons.person, size: 48)),
        const SizedBox(height: 20),
        for (final t in [
          'Personal Information',
          'Vehicle Information',
          'Documents',
          'Help & Support',
          'Terms',
          'Privacy',
        ])
          ListTile(title: Text(t), trailing: const Icon(Icons.chevron_right)),
        const SizedBox(height: 20),
        OutlinedButton(
          onPressed: () => ref.read(authProvider.notifier).logout(),
          child: const Text('LOGOUT'),
        ),
      ],
    ),
  );
}
