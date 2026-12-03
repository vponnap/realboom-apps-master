import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/money/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/phone_country_picker.dart';
import '../../data/split_fare_repository.dart';

/// One person the fare is split with.
class _Member {
  final name = TextEditingController();
  final phone = PhoneFieldController();

  void dispose() {
    name.dispose();
    phone.dispose();
  }
}

class SplitFareScreen extends ConsumerStatefulWidget {
  const SplitFareScreen({super.key, this.extra = const {}});

  final Map<String, dynamic> extra;

  @override
  ConsumerState<SplitFareScreen> createState() => _SplitFareScreenState();
}

class _SplitFareScreenState extends ConsumerState<SplitFareScreen> {
  late final String _rideId;
  late final double _totalAmount;
  late final String _initiatorUserId;

  final List<_Member> _members = [];

  bool _isLoading = false;
  Map<String, dynamic>? _splitResult;

  @override
  void initState() {
    super.initState();
    _rideId = (widget.extra['rideId'] as String?) ?? '';
    _totalAmount = Money.fromJson(widget.extra['totalAmount'])?.doubleValue ?? 0.0;
    _initiatorUserId = (widget.extra['initiatorUserId'] as String?) ?? '';
    // Start with one member row.
    _addMemberRow();
  }

  @override
  void dispose() {
    for (final entry in _members) {
      entry.dispose();
    }
    super.dispose();
  }

  void _addMemberRow() {
    setState(() {
      _members.add(_Member());
    });
  }

  void _removeMemberRow(int index) {
    _members[index].dispose();
    setState(() {
      _members.removeAt(index);
    });
  }

  // Total people = initiator + members.
  double get _shareAmount {
    final totalPeople = _members.length + 1;
    if (totalPeople <= 0) return _totalAmount;
    return _totalAmount / totalPeople;
  }

  bool get _canAddMore => _members.length < 3;

  Future<void> _submitSplit() async {
    // Validate all rows.
    for (int i = 0; i < _members.length; i++) {
      final name = _members[i].name.text.trim();
      final phone = _members[i].phone;
      if (name.isEmpty) {
        _showError('Please enter name for person ${i + 1}.');
        return;
      }
      if (!phone.isValid) {
        _showError('Please enter a valid phone number for person ${i + 1}.');
        return;
      }
    }

    setState(() => _isLoading = true);

    try {
      final memberList = _members
          .map((entry) => {
                'name': entry.name.text.trim(),
                'phoneNumber': entry.phone.e164,
              })
          .toList();

      final result = await ref
          .read(splitFareRepositoryProvider)
          .createSplitRequest(_rideId, _initiatorUserId, memberList);

      setState(() {
        _splitResult = result;
        _isLoading = false;
      });
    } catch (e) {
      setState(() => _isLoading = false);
      _showError('Failed to create split request. Please try again.');
    }
  }

  void _showError(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: AppColors.uiFFE53935,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Split Fare',
            subtitle: 'Share the ride cost with others',
          ),
          Expanded(
            child: _splitResult != null
                ? _buildResultView(context)
                : _buildFormView(context),
          ),
        ],
      ),
    );
  }

  Widget _buildFormView(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        _buildAmountSummaryCard(),
        const SizedBox(height: 16),
        ..._members.asMap().entries.map((entry) {
          return _buildMemberRow(entry.key, entry.value);
        }),
        const SizedBox(height: 8),
        if (_canAddMore)
          OutlinedButton.icon(
            onPressed: _addMemberRow,
            icon: Icon(Icons.person_add_outlined),
            label: Text('Add Person'),
            style: OutlinedButton.styleFrom(
              foregroundColor: AppColors.primary,
              side: BorderSide(color: AppColors.primary),
              minimumSize: const Size.fromHeight(50),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(12),
              ),
            ),
          ),
        const SizedBox(height: 16),
        FilledButton(
          onPressed: (_members.isEmpty || _isLoading) ? null : _submitSplit,
          style: FilledButton.styleFrom(
            backgroundColor: AppColors.primary,
            minimumSize: const Size.fromHeight(54),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
            ),
          ),
          child: _isLoading
              ? const SizedBox(
                  height: 22,
                  width: 22,
                  child: CircularProgressIndicator(
                    color: AppColors.white,
                    strokeWidth: 2.5,
                  ),
                )
              : Text(
                  'Split Fare',
                  style: TextStyle(
                    fontSize: 16,
                    fontWeight: FontWeight.w800,
                    color: AppColors.white,
                  ),
                ),
        ),
      ],
    );
  }

  Widget _buildAmountSummaryCard() {
    final share = _shareAmount;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppColors.border),
      ),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Total Amount',
                  style: TextStyle(
                    fontSize: 12,
                    color: AppColors.textSecondary,
                    fontWeight: FontWeight.w500,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  '₹${_totalAmount.toStringAsFixed(2)}',
                  style: TextStyle(
                    fontSize: 22,
                    fontWeight: FontWeight.w900,
                    color: AppColors.textPrimary,
                  ),
                ),
              ],
            ),
          ),
          Container(
            width: 1,
            height: 40,
            color: AppColors.border,
          ),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Each Pays',
                  style: TextStyle(
                    fontSize: 12,
                    color: AppColors.textSecondary,
                    fontWeight: FontWeight.w500,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  '₹${share.toStringAsFixed(2)}',
                  style: TextStyle(
                    fontSize: 22,
                    fontWeight: FontWeight.w900,
                    color: AppColors.primary,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildMemberRow(int index, _Member entry) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: AppColors.card,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: AppColors.border),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Text(
                  'Person ${index + 1}',
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textSecondary,
                  ),
                ),
                const Spacer(),
                IconButton(
                  icon: Icon(Icons.delete_outline, color: AppColors.uiFFE53935),
                  onPressed: () => _removeMemberRow(index),
                  tooltip: 'Remove',
                  padding: EdgeInsets.zero,
                  constraints: const BoxConstraints(),
                ),
              ],
            ),
            const SizedBox(height: 8),
            TextFormField(
              controller: entry.name,
              textCapitalization: TextCapitalization.words,
              decoration: const InputDecoration(
                labelText: 'Name',
                prefixIcon: Icon(Icons.person_outline),
              ),
              onChanged: (_) => setState(() {}),
            ),
            const SizedBox(height: 10),
            PhoneNumberField(
              controller: entry.phone,
              decoration: const InputDecoration(labelText: 'Phone Number'),
              onChanged: (_) => setState(() {}),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildResultView(BuildContext context) {
    final result = _splitResult!;
    final splitId = result['splitId']?.toString() ?? '';
    final members = result['members'] as List<dynamic>? ?? [];
    final shareAmount = Money.fromJson(result['shareAmount'])?.doubleValue ?? _shareAmount;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: AppColors.success.withValues(alpha: 0.08),
            borderRadius: BorderRadius.circular(12),
            border: Border.all(
              color: AppColors.success.withValues(alpha: 0.4),
            ),
          ),
          child: Row(
            children: [
              Icon(Icons.check_circle_outline, color: AppColors.success, size: 28),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Split Request Created',
                      style: TextStyle(
                        fontWeight: FontWeight.w800,
                        fontSize: 15,
                      ),
                    ),
                    if (splitId.isNotEmpty)
                      Text(
                        'ID: $splitId',
                        style: TextStyle(
                          fontSize: 12,
                          color: AppColors.textSecondary,
                        ),
                      ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        Text(
          'Payment Breakdown',
          style: TextStyle(
            fontSize: 15,
            fontWeight: FontWeight.w800,
            color: AppColors.textPrimary,
          ),
        ),
        const SizedBox(height: 10),
        // Initiator row
        _buildBreakdownTile('You (initiator)', shareAmount),
        // Other members
        if (members.isNotEmpty)
          ...members.map((m) {
            final memberMap = m is Map ? Map<String, dynamic>.from(m) : <String, dynamic>{};
            final name = memberMap['name']?.toString() ?? 'Member';
            final amount = Money.fromJson(memberMap['shareAmount'])?.doubleValue ?? shareAmount;
            return _buildBreakdownTile(name, amount);
          })
        else
          ..._members.map((entry) {
            final name = entry.name.text.trim();
            return _buildBreakdownTile(
              name.isNotEmpty ? name : 'Member',
              shareAmount,
            );
          }),
        const SizedBox(height: 24),
        FilledButton(
          onPressed: () => context.pop(),
          style: FilledButton.styleFrom(
            backgroundColor: AppColors.primary,
            minimumSize: const Size.fromHeight(54),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(12),
            ),
          ),
          child: Text(
            'Done',
            style: TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.w800,
              color: AppColors.white,
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildBreakdownTile(String name, double amount) {
    return Container(
      margin: const EdgeInsets.only(bottom: 8),
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: AppColors.border),
      ),
      child: Row(
        children: [
          Icon(Icons.person_outline, size: 18, color: AppColors.textSecondary),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              name,
              style: TextStyle(
                fontSize: 14,
                fontWeight: FontWeight.w600,
                color: AppColors.textPrimary,
              ),
            ),
          ),
          Text(
            '₹${amount.toStringAsFixed(2)}',
            style: TextStyle(
              fontSize: 15,
              fontWeight: FontWeight.w800,
              color: AppColors.primary,
            ),
          ),
        ],
      ),
    );
  }
}
