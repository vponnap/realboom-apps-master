/// Rider_WalletService customer DTOs (docs/WALLET_API_CONTRACT.md). Amounts
/// are [Money] (`{code, value}`; the legacy string form is still read); enum-like
/// fields stay raw codes and are labelled in the UI through the constants
/// file.
library;

import '../wallet_credits_constants.dart';
import '../../../core/money/money.dart';

String _str(Object? v, [String fallback = '']) =>
    v == null ? fallback : v.toString();

String? _strOrNull(Object? v) {
  if (v == null) return null;
  final s = v.toString();
  return s.isEmpty ? null : s;
}

int _int(Object? v) {
  if (v is int) return v;
  if (v is num) return v.toInt();
  return int.tryParse(_str(v)) ?? 0;
}

DateTime? _date(Object? v) {
  final s = _strOrNull(v);
  return s == null ? null : DateTime.tryParse(s);
}

List<T> _list<T>(Object? v, T Function(Map<String, dynamic>) parse) {
  if (v is! List) return <T>[];
  return v
      .whereType<Map>()
      .map((e) => parse(Map<String, dynamic>.from(e)))
      .toList();
}

/// Per-app totals of one account: what was credited from / spent in [appCode].
class AppTotals {
  const AppTotals({
    required this.appCode,
    required this.totalCredit,
    required this.totalDebit,
    this.lastEntryAt,
  });

  factory AppTotals.fromJson(Map<String, dynamic> json) => AppTotals(
    appCode: _str(json['appCode']),
    totalCredit: Money.fromJsonOrZero(json['totalCredit']),
    totalDebit: Money.fromJsonOrZero(json['totalDebit']),
    lastEntryAt: _date(json['lastEntryAt']),
  );

  final String appCode;
  final Money totalCredit;
  final Money totalDebit;
  final DateTime? lastEntryAt;
}

/// The caller's shared credit wallet (zero balances when no account exists yet).
class WalletSummary {
  const WalletSummary({
    required this.userId,
    required this.status,
    required this.balance,
    required this.held,
    required this.perApp,
    this.accountId,
    this.accountNo,
  });

  factory WalletSummary.fromJson(Map<String, dynamic> json) => WalletSummary(
    userId: _str(json['userId']),
    accountId: _strOrNull(json['accountId']),
    accountNo: _strOrNull(json['accountNo']),
    status: _str(json['status'], WalletCreditsCodes.accountActive),
    balance: Money.fromJsonOrZero(json['balance']),
    held: Money.fromJsonOrZero(json['held']),
    perApp: _list(json['perApp'], AppTotals.fromJson),
  );

  final String userId;
  final String? accountId;
  final String? accountNo;
  final String status;
  final Money balance;
  final Money held;
  final List<AppTotals> perApp;

  bool get isFrozen => status == WalletCreditsCodes.accountFrozen;
  bool get isClosed => status == WalletCreditsCodes.accountClosed;
  bool get hasHeld => held.isPositive;

  /// No account yet, or an account that has never moved.
  bool get isEmpty =>
      balance.isZero && !hasHeld && perApp.isEmpty;
}

/// One ledger line of the caller's wallet.
class EntryView {
  const EntryView({
    required this.entryId,
    required this.journalId,
    required this.journalType,
    required this.direction,
    required this.amount,
    required this.appCode,
    required this.balanceAfter,
    required this.journalStatus,
    this.postedAt,
    this.description,
    this.referenceType,
    this.referenceId,
    this.counterpartyUserId,
  });

  factory EntryView.fromJson(Map<String, dynamic> json) => EntryView(
    entryId: _str(json['entryId']),
    journalId: _str(json['journalId']),
    journalType: _str(json['journalType']),
    direction: _str(json['direction']),
    amount: Money.fromJsonOrZero(json['amount']),
    appCode: _str(json['appCode']),
    balanceAfter: Money.fromJsonOrZero(json['balanceAfter']),
    postedAt: _date(json['postedAt']),
    description: _strOrNull(json['description']),
    referenceType: _strOrNull(json['referenceType']),
    referenceId: _strOrNull(json['referenceId']),
    counterpartyUserId: _strOrNull(json['counterpartyUserId']),
    journalStatus: _str(json['journalStatus']),
  );

  final String entryId;
  final String journalId;
  final String journalType;
  final String direction;
  final Money amount;
  final String appCode;
  final Money balanceAfter;
  final DateTime? postedAt;
  final String? description;
  final String? referenceType;
  final String? referenceId;
  final String? counterpartyUserId;
  final String journalStatus;

  bool get isCredit => direction == WalletCreditsCodes.directionCredit;
  bool get isReversed => journalStatus == WalletCreditsCodes.journalReversed;
}

/// A credit lot: where some of the caller's credits came from.
class LotView {
  const LotView({
    required this.lotId,
    required this.sourceAppCode,
    required this.sourceType,
    required this.originalAmount,
    required this.remainingAmount,
    this.sourceAgentId,
    this.createdAt,
  });

  factory LotView.fromJson(Map<String, dynamic> json) => LotView(
    lotId: _str(json['lotId']),
    sourceAppCode: _str(json['sourceAppCode']),
    sourceType: _str(json['sourceType']),
    sourceAgentId: _strOrNull(json['sourceAgentId']),
    originalAmount: Money.fromJsonOrZero(json['originalAmount']),
    remainingAmount: Money.fromJsonOrZero(json['remainingAmount']),
    createdAt: _date(json['createdAt']),
  );

  final String lotId;
  final String sourceAppCode;
  final String sourceType;
  final String? sourceAgentId;
  final Money originalAmount;
  final Money remainingAmount;
  final DateTime? createdAt;
}

/// How much of a lot a spend used, and in which app.
class AllocationView {
  const AllocationView({
    required this.lotId,
    required this.sourceAppCode,
    required this.amount,
    required this.consumingAppCode,
    this.sourceAgentId,
  });

  factory AllocationView.fromJson(Map<String, dynamic> json) => AllocationView(
    lotId: _str(json['lotId']),
    sourceAppCode: _str(json['sourceAppCode']),
    sourceAgentId: _strOrNull(json['sourceAgentId']),
    amount: Money.fromJsonOrZero(json['amount']),
    consumingAppCode: _str(json['consumingAppCode']),
  );

  final String lotId;
  final String sourceAppCode;
  final String? sourceAgentId;
  final Money amount;
  final String consumingAppCode;
}

/// One double-entry line of a journal.
class JournalEntryLine {
  const JournalEntryLine({
    required this.accountId,
    required this.accountNo,
    required this.accountType,
    required this.ownerType,
    required this.ownerId,
    required this.direction,
    required this.amount,
    required this.appCode,
    required this.balanceAfter,
  });

  factory JournalEntryLine.fromJson(Map<String, dynamic> json) =>
      JournalEntryLine(
        accountId: _str(json['accountId']),
        accountNo: _str(json['accountNo']),
        accountType: _str(json['accountType']),
        ownerType: _str(json['ownerType']),
        ownerId: _str(json['ownerId']),
        direction: _str(json['direction']),
        amount: Money.fromJsonOrZero(json['amount']),
        appCode: _str(json['appCode']),
        balanceAfter: Money.fromJsonOrZero(json['balanceAfter']),
      );

  final String accountId;
  final String accountNo;
  final String accountType;
  final String ownerType;
  final String ownerId;
  final String direction;
  final Money amount;
  final String appCode;
  final Money balanceAfter;
}

/// A journal with its entries, the lots it created and the lots it spent from.
class JournalDetail {
  const JournalDetail({
    required this.journalId,
    required this.journalType,
    required this.status,
    required this.appCode,
    required this.totalAmount,
    required this.entries,
    required this.lots,
    required this.allocations,
    this.idempotencyKey,
    this.initiatedByUserId,
    this.initiatedByRole,
    this.subjectUserId,
    this.referenceType,
    this.referenceId,
    this.reversalOfJournalId,
    this.description,
    this.correlationId,
    this.postedAt,
    this.replayed = false,
  });

  factory JournalDetail.fromJson(Map<String, dynamic> json) => JournalDetail(
    journalId: _str(json['journalId']),
    journalType: _str(json['journalType']),
    status: _str(json['status']),
    appCode: _str(json['appCode']),
    idempotencyKey: _strOrNull(json['idempotencyKey']),
    initiatedByUserId: _strOrNull(json['initiatedByUserId']),
    initiatedByRole: _strOrNull(json['initiatedByRole']),
    subjectUserId: _strOrNull(json['subjectUserId']),
    referenceType: _strOrNull(json['referenceType']),
    referenceId: _strOrNull(json['referenceId']),
    reversalOfJournalId: _strOrNull(json['reversalOfJournalId']),
    description: _strOrNull(json['description']),
    correlationId: _strOrNull(json['correlationId']),
    postedAt: _date(json['postedAt']),
    totalAmount: Money.fromJsonOrZero(json['totalAmount']),
    replayed: json['replayed'] == true,
    entries: _list(json['entries'], JournalEntryLine.fromJson),
    lots: _list(json['lots'], LotView.fromJson),
    allocations: _list(json['allocations'], AllocationView.fromJson),
  );

  final String journalId;
  final String journalType;
  final String status;
  final String appCode;
  final String? idempotencyKey;
  final String? initiatedByUserId;
  final String? initiatedByRole;
  final String? subjectUserId;
  final String? referenceType;
  final String? referenceId;
  final String? reversalOfJournalId;
  final String? description;
  final String? correlationId;
  final DateTime? postedAt;
  final Money totalAmount;
  final bool replayed;
  final List<JournalEntryLine> entries;
  final List<LotView> lots;
  final List<AllocationView> allocations;

  bool get isReversed => status == WalletCreditsCodes.journalReversed;
}

/// A page of results (`page` is 0-based).
class PageResult<T> {
  const PageResult({
    required this.content,
    required this.page,
    required this.size,
    required this.totalElements,
    required this.totalPages,
  });

  factory PageResult.fromJson(
    Map<String, dynamic> json,
    T Function(Map<String, dynamic>) parseItem,
  ) => PageResult(
    content: _list(json['content'], parseItem),
    page: _int(json['page']),
    size: _int(json['size']),
    totalElements: _int(json['totalElements']),
    totalPages: _int(json['totalPages']),
  );

  final List<T> content;
  final int page;
  final int size;
  final int totalElements;
  final int totalPages;

  bool get hasMore => page + 1 < totalPages;
}
