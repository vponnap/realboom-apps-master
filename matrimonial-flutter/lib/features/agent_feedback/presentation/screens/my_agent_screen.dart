import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/network/api_exception.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../data/agent_feedback_repository.dart';
import '../../domain/my_complaint.dart';
import '../../providers/agent_feedback_providers.dart';

/// "My agent": rate the agent who looks after the member, tell the franchise
/// (or head office) about a problem, and follow what became of it.
class MyAgentScreen extends ConsumerStatefulWidget {
  const MyAgentScreen({super.key});

  @override
  ConsumerState<MyAgentScreen> createState() => _MyAgentScreenState();
}

class _MyAgentScreenState extends ConsumerState<MyAgentScreen> {
  static const int _commentMax = 1000;
  static const int _messageMax = 2000;

  final _commentController = TextEditingController();
  final _messageController = TextEditingController();
  int _score = 0;
  String? _category;
  bool _rating = false;
  bool _complaining = false;

  @override
  void dispose() {
    _commentController.dispose();
    _messageController.dispose();
    super.dispose();
  }

  /// The translated message for an error with its own copy here, otherwise
  /// the generic friendly one.
  String _errorText(AppLocalizations l10n, Object error) {
    if (error is ApiException) {
      switch (error.errorCode) {
        case 'RATING_NOT_ALLOWED':
          return l10n.myAgentErrorNoAgent;
        case 'RATING_ALREADY_GIVEN':
          return l10n.myAgentErrorAlreadyRated;
        case 'CONTACT_INFO_NOT_ALLOWED':
          return l10n.errorContactInfoNotAllowed;
      }
    }
    return friendlyErrorMessage(error);
  }

  void _snack(String text) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));
  }

  Future<void> _submitRating() async {
    final l10n = AppLocalizations.of(context);
    if (_score < 1) {
      _snack(l10n.myAgentChooseScore);
      return;
    }
    setState(() => _rating = true);
    try {
      final comment = _commentController.text.trim();
      await ref
          .read(agentFeedbackRepositoryProvider)
          .rate(score: _score, comment: comment.isEmpty ? null : comment);
      if (!mounted) return;
      _snack(l10n.myAgentRated);
      setState(() {
        _score = 0;
        _commentController.clear();
      });
    } catch (e) {
      if (!mounted) return;
      _snack(_errorText(l10n, e));
    } finally {
      if (mounted) setState(() => _rating = false);
    }
  }

  Future<void> _submitComplaint() async {
    final l10n = AppLocalizations.of(context);
    final message = _messageController.text.trim();
    if (_category == null || message.isEmpty) {
      _snack(l10n.myAgentComplaintRequired);
      return;
    }
    setState(() => _complaining = true);
    try {
      await ref
          .read(agentFeedbackRepositoryProvider)
          .complain(category: _category!, message: message);
      if (!mounted) return;
      _snack(l10n.myAgentComplained);
      setState(() {
        _category = null;
        _messageController.clear();
      });
      ref.invalidate(myComplaintsProvider);
    } catch (e) {
      if (!mounted) return;
      _snack(_errorText(l10n, e));
    } finally {
      if (mounted) setState(() => _complaining = false);
    }
  }

  String _categoryLabel(AppLocalizations l10n, String code) {
    switch (code) {
      case 'NO_RESPONSE':
        return l10n.myAgentCategoryNoResponse;
      case 'CONDUCT':
        return l10n.myAgentCategoryConduct;
      case 'FEES':
        return l10n.myAgentCategoryFees;
      default:
        return l10n.myAgentCategoryOther;
    }
  }

  String _statusLabel(AppLocalizations l10n, ComplaintStatus status) {
    switch (status) {
      case ComplaintStatus.open:
        return l10n.myAgentStatusOpen;
      case ComplaintStatus.escalated:
        return l10n.myAgentStatusEscalated;
      case ComplaintStatus.resolved:
        return l10n.myAgentStatusResolved;
    }
  }

  Widget _card(BuildContext context, {required List<Widget> children}) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: children,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final complaintsAsync = ref.watch(myComplaintsProvider);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.myAgentTitle, showBackButton: true),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Text(l10n.myAgentSubtitle),
          const SizedBox(height: 16),
          _card(
            context,
            children: [
              Text(
                l10n.myAgentRateTitle,
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 4),
              Text(l10n.myAgentRateHint),
              const SizedBox(height: 8),
              Row(
                children: [
                  for (var s = 1; s <= 5; s++)
                    IconButton(
                      tooltip: '$s / 5',
                      onPressed: () => setState(() => _score = s),
                      icon: Icon(
                        s <= _score ? Icons.star : Icons.star_border,
                        color: s <= _score ? Colors.amber : palette.border,
                        size: 32,
                      ),
                    ),
                ],
              ),
              TextField(
                controller: _commentController,
                maxLength: _commentMax,
                maxLines: 3,
                decoration: InputDecoration(labelText: l10n.myAgentCommentHint),
              ),
              const SizedBox(height: 8),
              PrimaryButton(
                label: l10n.myAgentRateAction,
                loading: _rating,
                onPressed: _submitRating,
              ),
            ],
          ),
          const SizedBox(height: 16),
          _card(
            context,
            children: [
              Text(
                l10n.myAgentComplainTitle,
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 4),
              Text(l10n.myAgentComplainHint),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                initialValue: _category,
                decoration: InputDecoration(
                  labelText: l10n.myAgentCategoryLabel,
                ),
                items: [
                  for (final code in complaintCategories)
                    DropdownMenuItem(
                      value: code,
                      child: Text(_categoryLabel(l10n, code)),
                    ),
                ],
                onChanged: (value) => setState(() => _category = value),
              ),
              const SizedBox(height: 8),
              TextField(
                controller: _messageController,
                maxLength: _messageMax,
                maxLines: 5,
                decoration: InputDecoration(labelText: l10n.myAgentMessageHint),
              ),
              const SizedBox(height: 8),
              PrimaryButton(
                label: l10n.myAgentComplainAction,
                loading: _complaining,
                onPressed: _submitComplaint,
              ),
            ],
          ),
          const SizedBox(height: 16),
          _card(
            context,
            children: [
              Text(
                l10n.myAgentMineTitle,
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 8),
              complaintsAsync.when(
                loading: () => const Center(child: CircularProgressIndicator()),
                error: (e, _) => Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(friendlyErrorMessage(e)),
                    TextButton(
                      onPressed: () => ref.invalidate(myComplaintsProvider),
                      child: Text(l10n.myAgentRetry),
                    ),
                  ],
                ),
                data: (complaints) {
                  if (complaints.isEmpty) return Text(l10n.myAgentNone);
                  return Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      for (final c in complaints) ...[
                        const Divider(),
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Expanded(
                              child: Text(
                                _categoryLabel(l10n, c.category),
                                style: const TextStyle(
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ),
                            Text(_statusLabel(l10n, c.status)),
                          ],
                        ),
                        const SizedBox(height: 4),
                        Text(c.message),
                        if (c.resolution != null && c.resolution!.isNotEmpty)
                          Padding(
                            padding: const EdgeInsets.only(top: 4),
                            child: Text(c.resolution!),
                          ),
                      ],
                    ],
                  );
                },
              ),
            ],
          ),
        ],
      ),
    );
  }
}
