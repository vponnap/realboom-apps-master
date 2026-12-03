import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_confirmation_dialog.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/phone_country_picker.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../auth/providers/auth_provider.dart';

class DeleteAccountConfirmationScreen extends ConsumerStatefulWidget {
  const DeleteAccountConfirmationScreen({super.key});

  @override
  ConsumerState<DeleteAccountConfirmationScreen> createState() =>
      _DeleteAccountConfirmationScreenState();
}

class _DeleteAccountConfirmationScreenState
    extends ConsumerState<DeleteAccountConfirmationScreen> {
  final reason = TextEditingController();
  final mobile = PhoneFieldController();
  bool deleting = false;

  @override
  void dispose() {
    reason.dispose();
    mobile.dispose();
    super.dispose();
  }

  Future<void> _deleteAccount() async {
    if (deleting) return;
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: 'Permanently delete account?',
      message: 'This removes your profile, saved places, ride history, wallet '
          'activity, support tickets and preferences. This cannot be undone.',
      confirmLabel: 'Delete',
      icon: Icons.delete_forever_rounded,
      confirmIcon: Icons.delete_forever_rounded,
      tone: AppConfirmationTone.danger,
      barrierDismissible: false,
    );
    if (!confirmed) return;

    setState(() => deleting = true);
    try {
      final userId = await ref.read(secureStorageProvider).getUserId();
      if (userId == null || userId.isEmpty) {
        throw Exception('Your session has expired. Please sign in again.');
      }
      await ref.read(authRepositoryProvider).deleteAccount(
            userId: userId,
            phoneNumber: mobile.e164,
            reason: reason.text,
          );
      await ref.read(authStateProvider.notifier).logout();
      if (mounted) context.go('/login');
    } catch (error) {
      if (!mounted) return;
      final message = error
          .toString()
          .replaceFirst(RegExp(r'^DioException \[.*?\]:\s*'), '')
          .replaceFirst(RegExp(r'^Exception: '), '');
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: context.palette.error),
      );
    } finally {
      if (mounted) setState(() => deleting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final canDelete = mobile.isValid;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Delete Account',
            subtitle: 'Review the consequences before continuing',
          ),
          Expanded(
            child: AppContentSurface(
              child: ListView(
                keyboardDismissBehavior:
                    ScrollViewKeyboardDismissBehavior.onDrag,
                padding: const EdgeInsets.fromLTRB(20, 22, 20, 36),
                children: [
                  Container(
                    padding: const EdgeInsets.all(20),
                    decoration: BoxDecoration(
                      color: palette.error.withValues(alpha: 0.08),
                      borderRadius: BorderRadius.circular(24),
                      border: Border.all(
                        color: palette.error.withValues(alpha: 0.20),
                      ),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            Container(
                              width: 54,
                              height: 54,
                              decoration: BoxDecoration(
                                color: palette.error,
                                borderRadius: BorderRadius.circular(17),
                                boxShadow: [
                                  BoxShadow(
                                    color:
                                        palette.error.withValues(alpha: 0.22),
                                    blurRadius: 14,
                                    offset: const Offset(0, 5),
                                  ),
                                ],
                              ),
                              child: const Icon(
                                Icons.delete_forever_rounded,
                                color: AppColors.white,
                                size: 29,
                              ),
                            ),
                            const SizedBox(width: 15),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    'Permanent account deletion',
                                    style: TextStyle(
                                      color: palette.textPrimary,
                                      fontSize: 17,
                                      fontWeight: FontWeight.w900,
                                    ),
                                  ),
                                  const SizedBox(height: 3),
                                  Text(
                                    'This action cannot be undone',
                                    style: TextStyle(
                                      color: palette.error,
                                      fontSize: 12,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 17),
                        Text(
                          'Deleting your account permanently removes your '
                          'personal details, saved places and ride history.',
                          style: TextStyle(
                            color: palette.textSecondary,
                            fontSize: 13,
                            height: 1.5,
                          ),
                        ),
                        const SizedBox(height: 15),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 13,
                            vertical: 10,
                          ),
                          decoration: BoxDecoration(
                            color: palette.card.withValues(alpha: 0.72),
                            borderRadius: BorderRadius.circular(13),
                            border: Border.all(
                              color: palette.error.withValues(alpha: 0.14),
                            ),
                          ),
                          child: Row(
                            children: [
                              Icon(
                                Icons.info_outline_rounded,
                                color: palette.error,
                                size: 18,
                              ),
                              const SizedBox(width: 9),
                              Expanded(
                                child: Text(
                                  'Download any receipts you need before continuing.',
                                  style: TextStyle(
                                    color: palette.textSecondary,
                                    fontSize: 11,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 24),
                  Text(
                    'Before you continue',
                    style: TextStyle(
                      color: palette.textPrimary,
                      fontSize: 17,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 12),
                  const _Impact(
                    icon: Icons.history_rounded,
                    text: 'Trip and booking history will be removed.',
                  ),
                  const _Impact(
                    icon: Icons.account_balance_wallet_outlined,
                    text: 'Resolve wallet balances and pending refunds first.',
                  ),
                  const _Impact(
                    icon: Icons.login_rounded,
                    text: 'You will be signed out on all devices.',
                  ),
                  const SizedBox(height: 22),
                  TextField(
                    controller: reason,
                    minLines: 4,
                    maxLines: 6,
                    decoration: const InputDecoration(
                      labelText: 'Reason for leaving (optional)',
                      hintText: 'Tell us what we could improve',
                      alignLabelWithHint: true,
                    ),
                  ),
                  const SizedBox(height: 18),
                  Text(
                    'Confirm your mobile number',
                    style: TextStyle(
                      color: palette.textPrimary,
                      fontSize: 15,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    'Enter the mobile number linked to your account.',
                    style: TextStyle(color: palette.textMuted, fontSize: 12),
                  ),
                  const SizedBox(height: 12),
                  PhoneNumberField(
                    controller: mobile,
                    onChanged: (_) => setState(() {}),
                    decoration: const InputDecoration(
                      hintText: 'Enter mobile number',
                    ),
                  ),
                  const SizedBox(height: 22),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.icon(
                      onPressed: canDelete && !deleting ? _deleteAccount : null,
                      style: FilledButton.styleFrom(
                        backgroundColor: palette.error,
                        foregroundColor: AppColors.white,
                        minimumSize: const Size.fromHeight(54),
                      ),
                      icon: deleting
                          ? const AnimatedCarLoader(
                              compact: true,
                              onPrimary: true,
                            )
                          : const Icon(Icons.delete_forever_rounded),
                      label: Text(
                        deleting
                            ? 'Deleting account...'
                            : 'Permanently delete my account',
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _Impact extends StatelessWidget {
  const _Impact({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Row(
        children: [
          Icon(icon, color: palette.error, size: 20),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              text,
              style: TextStyle(
                color: palette.textSecondary,
                fontSize: 13,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
