import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/app_dropdown.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../messaging/providers/conversation_providers.dart';
import '../../providers/success_story_controller.dart';

/// Submission requires a mutual ACCEPTED Interest with the named partner —
/// picking from the caller's existing conversations (which only exist once
/// an Interest is accepted) guarantees a valid target rather than asking
/// for a raw profile id. With no conversations at all, the form itself is
/// hidden behind a locked empty-state rather than shown non-functional.
class SubmitSuccessStoryScreen extends ConsumerStatefulWidget {
  const SubmitSuccessStoryScreen({super.key});

  @override
  ConsumerState<SubmitSuccessStoryScreen> createState() =>
      _SubmitSuccessStoryScreenState();
}

class _SubmitSuccessStoryScreenState
    extends ConsumerState<SubmitSuccessStoryScreen> {
  final _titleController = TextEditingController();
  final _storyController = TextEditingController();
  String? _partnerProfileId;

  @override
  void dispose() {
    _titleController.dispose();
    _storyController.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final l10n = AppLocalizations.of(context);
    if (_partnerProfileId == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(l10n.submitStorySelectMatchFirst)),
      );
      return;
    }
    if (_titleController.text.trim().isEmpty ||
        _storyController.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(l10n.submitStoryTitleAndStoryRequired)),
      );
      return;
    }
    final ok = await ref
        .read(submitSuccessStoryControllerProvider.notifier)
        .submit(
          partnerProfileId: _partnerProfileId!,
          title: _titleController.text.trim(),
          story: _storyController.text.trim(),
        );
    if (!mounted) return;
    if (ok) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(l10n.submitStoryThankYou)));
      context.pop();
    } else {
      final error = ref.read(submitSuccessStoryControllerProvider).error;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            error != null
                ? friendlyErrorMessage(error)
                : l10n.submitStoryCouldNotSubmit,
          ),
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final conversationsAsync = ref.watch(conversationsProvider);
    final submitting = ref
        .watch(submitSuccessStoryControllerProvider)
        .isLoading;

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.successStoriesShareYourStory,
        showBackButton: true,
      ),
      body: conversationsAsync.when(
        loading: () => const AppLoading(),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(conversationsProvider),
        ),
        data: (conversations) {
          if (conversations.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.lock,
              title: l10n.submitStoryNoMatchesTitle,
              subtitle: l10n.submitStoryNoMatchesSubtitle,
              action: OutlinedButton(
                onPressed: () => context.go('/search'),
                child: Text(l10n.submitStoryFindMatches),
              ),
            );
          }

          return ListView(
            padding: const EdgeInsets.all(20),
            children: [
              Container(
                padding: const EdgeInsets.all(18),
                decoration: BoxDecoration(
                  color: palette.card,
                  borderRadius: BorderRadius.circular(20),
                  border: Border.all(color: palette.border),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Icon(
                          PhosphorIconsBold.heart,
                          size: 18,
                          color: palette.kumkum,
                        ),
                        const SizedBox(width: 8),
                        Text(
                          l10n.submitStoryYourStoryLabel,
                          style: Theme.of(context).textTheme.titleSmall,
                        ),
                      ],
                    ),
                    const SizedBox(height: 16),
                    AppDropdown<String>(
                      value: _partnerProfileId,
                      items: [for (final c in conversations) c.otherProfileId],
                      itemLabel: (id) => conversations
                          .firstWhere((c) => c.otherProfileId == id)
                          .otherProfileFullName,
                      labelText: l10n.submitStoryYourMatchLabel,
                      onChanged: (v) => setState(() => _partnerProfileId = v),
                    ),
                    const SizedBox(height: 16),
                    TextField(
                      controller: _titleController,
                      decoration: InputDecoration(
                        labelText: l10n.submitStoryTitleFieldLabel,
                      ),
                    ),
                    const SizedBox(height: 16),
                    TextField(
                      controller: _storyController,
                      maxLines: 6,
                      decoration: InputDecoration(
                        labelText: l10n.submitStoryYourStoryLabel,
                        alignLabelWithHint: true,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 24),
              PrimaryButton(
                label: l10n.submitStorySubmitButton,
                loading: submitting,
                onPressed: _submit,
              ),
            ],
          );
        },
      ),
    );
  }
}
