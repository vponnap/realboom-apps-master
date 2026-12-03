import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../data/booking_repository.dart';
import '../../providers/booking_flow_provider.dart';

class DriverFeedbackScreen extends ConsumerStatefulWidget {
  const DriverFeedbackScreen({super.key});

  @override
  ConsumerState<DriverFeedbackScreen> createState() =>
      _DriverFeedbackScreenState();
}

class _DriverFeedbackScreenState
    extends ConsumerState<DriverFeedbackScreen> {
  final _commentCtrl = TextEditingController();
  int _rating = 5;
  bool _submitting = false;
  int? _hoveredStar;

  static const _labels = [
    'Terrible',
    'Poor',
    'Average',
    'Good',
    'Excellent',
  ];

  static const _quickTags = [
    ('On time', Icons.schedule_rounded),
    ('Clean car', Icons.airline_seat_recline_normal_rounded),
    ('Safe driving', Icons.shield_rounded),
    ('Friendly', Icons.sentiment_satisfied_rounded),
    ('Smooth ride', Icons.route_rounded),
    ('Professional', Icons.star_half_rounded),
  ];

  final _selectedTags = <String>{};

  @override
  void dispose() {
    _commentCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_submitting) return;
    final flow = ref.read(bookingFlowProvider);
    final rideId = flow.rideId;
    final userId = await ref.read(secureStorageProvider).getUserId();
    if (rideId == null || userId == null || userId.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Ride details are not available.')),
      );
      return;
    }
    setState(() => _submitting = true);

    final comment = [
      if (_selectedTags.isNotEmpty) _selectedTags.join(', '),
      if (_commentCtrl.text.trim().isNotEmpty) _commentCtrl.text.trim(),
    ].join(' — ');

    try {
      await ref.read(bookingRepositoryProvider).submitFeedback(
            userId: userId,
            rideId: rideId,
            driverId: flow.driverAssignment?.driverId,
            rating: _rating,
            content: comment,
          );
      if (mounted) context.go('/home');
    } catch (_) {
      if (!mounted) return;
      setState(() => _submitting = false);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Unable to submit feedback.')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final size = MediaQuery.of(context).size;

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) context.go('/home');
      },
      child: Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          // ── Gradient header ─────────────────────────────────────────
          SizedBox(
            height: size.height * 0.34,
            child: Stack(
              children: [
                Container(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [AppColors.primaryDark, AppColors.primary],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                  ),
                ),
                Positioned(
                  top: -40,
                  right: -40,
                  child: _Circle(190, 0.06),
                ),
                Positioned(
                  bottom: 10,
                  left: -30,
                  child: _Circle(110, 0.04),
                ),
                SafeArea(
                  bottom: false,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(24, 16, 24, 0),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        // Close
                        Container(
                          width: 38,
                          height: 38,
                          decoration: BoxDecoration(
                            color: AppColors.white.withValues(alpha: 0.15),
                            shape: BoxShape.circle,
                          ),
                          child: IconButton(
                            padding: EdgeInsets.zero,
                            icon: Icon(Icons.close_rounded,
                                color: AppColors.white, size: 18),
                            onPressed: () => context.go('/home'),
                          ),
                        ),
                        const Spacer(),
                        // Star icon
                        Container(
                          width: 56,
                          height: 56,
                          decoration: BoxDecoration(
                            color: AppColors.amber.withValues(alpha: 0.15),
                            borderRadius: BorderRadius.circular(16),
                            border: Border.all(
                              color: AppColors.amber.withValues(alpha: 0.30),
                            ),
                          ),
                          child: Icon(Icons.star_rounded,
                              color: AppColors.amber, size: 30),
                        ),
                        const SizedBox(height: 14),
                        Text(
                          'Rate Your Ride',
                          style: TextStyle(
                            color: AppColors.white,
                            fontSize: 26,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                        const SizedBox(height: 6),
                        Text(
                          'Your feedback helps us improve the experience',
                          style: TextStyle(
                            color: AppColors.white.withValues(alpha: 0.70),
                            fontSize: 13,
                            height: 1.5,
                          ),
                        ),
                        const SizedBox(height: 22),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),

          // ── Card body ────────────────────────────────────────────────
          Expanded(
            child: Container(
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius:
                    const BorderRadius.vertical(top: Radius.circular(28)),
              ),
              child: ListView(
                keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.fromLTRB(24, 28, 24, 32),
                children: [
                  // ── Star rating row ───────────────────────────────────
                  Center(
                    child: Column(
                      children: [
                        Row(
                          mainAxisSize: MainAxisSize.min,
                          children: List.generate(5, (i) {
                            final index = i + 1;
                            final filled =
                                index <= (_hoveredStar ?? _rating);
                            return GestureDetector(
                              onTap: () =>
                                  setState(() => _rating = index),
                              onHorizontalDragUpdate: (d) {
                                final localX = d.localPosition.dx;
                                final starWidth = 48.0;
                                final newRating =
                                    ((localX / starWidth).ceil())
                                        .clamp(1, 5);
                                setState(() => _rating = newRating);
                              },
                              child: Padding(
                                padding: const EdgeInsets.symmetric(
                                    horizontal: 4),
                                child: Icon(
                                  filled
                                      ? Icons.star_rounded
                                      : Icons.star_outline_rounded,
                                  size: 44,
                                  color: filled
                                      ? AppColors.amber600
                                      : palette.border,
                                ),
                              ),
                            );
                          }),
                        ),
                        const SizedBox(height: 8),
                        AnimatedSwitcher(
                          duration: const Duration(milliseconds: 200),
                          child: Text(
                            _labels[_rating - 1],
                            key: ValueKey(_rating),
                            style: TextStyle(
                              color: _rating >= 4
                                  ? AppColors.uiFF0A7A42
                                  : _rating >= 3
                                      ? AppColors.amber700
                                      : AppColors.error,
                              fontSize: 15,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),

                  const SizedBox(height: 24),
                  Divider(color: palette.border),
                  const SizedBox(height: 20),

                  // ── Quick tags ────────────────────────────────────────
                  Text(
                    'WHAT WENT WELL?',
                    style: TextStyle(
                      color: palette.textMuted,
                      fontSize: 11,
                      fontWeight: FontWeight.w700,
                      letterSpacing: 0.8,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: _quickTags.map((tag) {
                      final (label, icon) = tag;
                      final selected = _selectedTags.contains(label);
                      return GestureDetector(
                        onTap: () => setState(() {
                          if (selected) {
                            _selectedTags.remove(label);
                          } else {
                            _selectedTags.add(label);
                          }
                        }),
                        child: AnimatedContainer(
                          duration: const Duration(milliseconds: 160),
                          padding: const EdgeInsets.symmetric(
                              horizontal: 12, vertical: 8),
                          decoration: BoxDecoration(
                            color: selected
                                ? AppColors.primary
                                : palette.background,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(
                              color: selected
                                  ? AppColors.primary
                                  : palette.border,
                            ),
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                icon,
                                size: 14,
                                color: selected
                                    ? AppColors.white
                                    : palette.textSecondary,
                              ),
                              const SizedBox(width: 6),
                              Text(
                                label,
                                style: TextStyle(
                                  color: selected
                                      ? AppColors.white
                                      : palette.textSecondary,
                                  fontSize: 13,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ],
                          ),
                        ),
                      );
                    }).toList(),
                  ),

                  const SizedBox(height: 24),

                  // ── Comment field ─────────────────────────────────────
                  Text(
                    'ADDITIONAL COMMENTS',
                    style: TextStyle(
                      color: palette.textMuted,
                      fontSize: 11,
                      fontWeight: FontWeight.w700,
                      letterSpacing: 0.8,
                    ),
                  ),
                  const SizedBox(height: 10),
                  TextFormField(
                    controller: _commentCtrl,
                    maxLines: 4,
                    maxLength: 300,
                    textInputAction: TextInputAction.done,
                    decoration: InputDecoration(
                      hintText: 'Tell us more about your experience…',
                      hintStyle:
                          TextStyle(color: palette.textMuted, fontSize: 14),
                    ),
                  ),

                  const SizedBox(height: 28),

                  // ── Submit button ─────────────────────────────────────
                  FilledButton(
                    onPressed: _submitting ? null : _submit,
                    style: FilledButton.styleFrom(
                      backgroundColor: AppColors.primary,
                      minimumSize: const Size.fromHeight(52),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(14),
                      ),
                    ),
                    child: _submitting
                        ? const SizedBox(
                            width: 22,
                            height: 22,
                            child: CircularProgressIndicator(
                                strokeWidth: 2.5, color: AppColors.white),
                          )
                        : Text(
                            'Submit Feedback',
                            style: TextStyle(
                              fontSize: 16,
                              fontWeight: FontWeight.w800,
                              color: AppColors.white,
                            ),
                          ),
                  ),

                  const SizedBox(height: 12),

                  // Skip
                  TextButton(
                    onPressed: _submitting ? null : () => context.go('/home'),
                    child: Text(
                      'Skip for now',
                      style: TextStyle(
                        color: palette.textMuted,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
      ),
    );
  }
}

class _Circle extends StatelessWidget {
  const _Circle(this.size, this.opacity);
  final double size;
  final double opacity;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: AppColors.white.withValues(alpha: opacity),
      ),
    );
  }
}
