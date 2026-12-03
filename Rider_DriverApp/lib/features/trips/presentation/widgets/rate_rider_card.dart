import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../data/customer_rating_repository.dart';
import '../trip_summary_constants.dart';

/// "Rate your rider" on the trip summary: 1 to 5 stars and an optional comment, sent once.
class RateRiderCard extends ConsumerStatefulWidget {
  const RateRiderCard({super.key, required this.rideId});

  final String rideId;

  @override
  ConsumerState<RateRiderCard> createState() => _RateRiderCardState();
}

class _RateRiderCardState extends ConsumerState<RateRiderCard> {
  final _comment = TextEditingController();
  int _stars = 0;
  bool _sending = false;
  bool _done = false;
  String? _error;

  @override
  void dispose() {
    _comment.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_stars == 0 || _sending) return;
    setState(() {
      _sending = true;
      _error = null;
    });
    try {
      await ref.read(customerRatingRepositoryProvider).submit(
            rideId: widget.rideId,
            rating: _stars,
            comment: _comment.text,
          );
      if (mounted) setState(() => _done = true);
    } on CustomerRatingException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } catch (_) {
      if (mounted) setState(() => _error = TripSummaryStrings.rateFailed);
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    if (_done) {
      return AppCard(
        key: const ValueKey(TripSummaryKeys.rateDone),
        child: Row(
          children: [
            Icon(Icons.check_circle_rounded, color: palette.success),
            const SizedBox(width: 12),
            const Expanded(child: Text(TripSummaryStrings.rateThanks)),
          ],
        ),
      );
    }
    return AppCard(
      key: const ValueKey(TripSummaryKeys.rateCard),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(TripSummaryStrings.rateTitle, style: Theme.of(context).textTheme.titleSmall),
          const SizedBox(height: 8),
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              for (var i = 1; i <= TripSummaryStrings.maxStars; i++)
                IconButton(
                  key: ValueKey('${TripSummaryKeys.ratingStarPrefix}$i'),
                  tooltip: TripSummaryStrings.starLabel(i),
                  onPressed: _sending ? null : () => setState(() => _stars = i),
                  icon: Icon(
                    i <= _stars ? Icons.star_rounded : Icons.star_outline_rounded,
                    color: palette.ratingGold,
                    size: 34,
                  ),
                ),
            ],
          ),
          TextField(
            controller: _comment,
            maxLength: TripSummaryStrings.commentMaxLength,
            maxLines: 2,
            decoration: const InputDecoration(hintText: TripSummaryStrings.rateCommentHint),
          ),
          if (_error != null) ...[
            Text(_error!, style: TextStyle(color: palette.error, fontWeight: FontWeight.w600)),
            const SizedBox(height: 8),
          ],
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              key: const ValueKey(TripSummaryKeys.rateSubmit),
              onPressed: _stars == 0 || _sending ? null : _submit,
              child: Text(_sending ? TripSummaryStrings.rateSending : TripSummaryStrings.rateSubmit),
            ),
          ),
        ],
      ),
    );
  }
}
