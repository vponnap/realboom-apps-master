import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'auth_controller.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/app_button.dart';

class SignupScreen extends ConsumerStatefulWidget {
  const SignupScreen({super.key});
  @override
  ConsumerState<SignupScreen> createState() => _SignupScreenState();
}

class _SignupScreenState extends ConsumerState<SignupScreen> {
  final form = GlobalKey<FormState>();
  final first = TextEditingController();
  final last = TextEditingController();
  final email = TextEditingController();
  final mobile = TextEditingController();
  final password = TextEditingController();
  @override
  void dispose() {
    first.dispose();
    last.dispose();
    email.dispose();
    mobile.dispose();
    password.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final auth = ref.watch(authControllerProvider);
    ref.listen(authControllerProvider, (_, next) {
      next.whenOrNull(
        data: (session) {
          if (session != null && mounted) Navigator.pop(context);
        },
        error:
            (e, _) => ScaffoldMessenger.of(
              context,
            ).showSnackBar(SnackBar(content: Text('$e'))),
      );
    });
    return Scaffold(
      appBar: AppBar(title: const Text('Create account')),
      body: Form(
        key: form,
        child: ListView(
          padding: const EdgeInsets.all(AppSpacing.xxl),
          children: [
            TextFormField(
              controller: first,
              decoration: const InputDecoration(labelText: 'First name'),
              validator: _required,
            ),
            const SizedBox(height: AppSpacing.md),
            TextFormField(
              controller: last,
              decoration: const InputDecoration(labelText: 'Last name'),
              validator: _required,
            ),
            const SizedBox(height: AppSpacing.md),
            TextFormField(
              controller: email,
              keyboardType: TextInputType.emailAddress,
              decoration: const InputDecoration(labelText: 'Email'),
              validator: _required,
            ),
            const SizedBox(height: AppSpacing.md),
            TextFormField(
              controller: mobile,
              keyboardType: TextInputType.phone,
              decoration: const InputDecoration(
                labelText: 'Mobile with country code',
              ),
              validator: _required,
            ),
            const SizedBox(height: AppSpacing.md),
            TextFormField(
              controller: password,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Password'),
              validator:
                  (v) =>
                      v == null || v.length < 8
                          ? 'Use at least 8 characters'
                          : null,
            ),
            const SizedBox(height: AppSpacing.xxl),
            AppButton(
              label: 'Create account',
              loading: auth.isLoading,
              onPressed: () {
                if (form.currentState!.validate()) {
                  ref
                      .read(authControllerProvider.notifier)
                      .register(
                        firstName: first.text.trim(),
                        lastName: last.text.trim(),
                        email: email.text.trim(),
                        mobile: mobile.text.trim(),
                        password: password.text,
                      );
                }
              },
            ),
          ],
        ),
      ),
    );
  }

  String? _required(String? value) =>
      value == null || value.trim().isEmpty ? 'Required' : null;
}
