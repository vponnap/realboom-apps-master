import '../timezone/app_date_time.dart';

import '../../l10n/generated/app_localizations.dart';

/// "2 hours ago", "yesterday", "3 Sep" — how long ago something happened, in
/// the terms a reader actually thinks in.
///
/// On activity lists (profile views, interests, messages) recency *is* the
/// signal: someone who looked an hour ago is worth acting on, someone from
/// March is not. A calendar stamp makes the reader do that arithmetic
/// themselves. Past roughly a week the arithmetic stops mattering and an
/// actual date is more useful than "37 days ago", so it switches over.
String relativeTime(DateTime timestamp, AppLocalizations l10n, {DateTime? now}) {
  final reference = now ?? DateTime.now();
  final elapsed = reference.difference(timestamp);

  // A clock skew between device and server can make a just-created row look
  // like it happened in the future; "just now" is the honest reading.
  if (elapsed.isNegative || elapsed.inMinutes < 1) return l10n.relativeTimeJustNow;
  if (elapsed.inMinutes < 60) {
    return l10n.relativeTimeMinutesAgo(elapsed.inMinutes);
  }
  if (elapsed.inHours < 24) {
    return l10n.relativeTimeHoursAgo(elapsed.inHours);
  }
  if (elapsed.inDays == 1) return l10n.relativeTimeYesterday;
  if (elapsed.inDays < 7) return l10n.relativeTimeDaysAgo(elapsed.inDays);

  return formatInZone(timestamp, 'd MMM');
}

/// The day header a timestamp belongs under: "Today", "Yesterday", or a date.
///
/// Compares calendar days rather than elapsed hours — something at 11pm and
/// something at 1am are different days to a reader even though they are two
/// hours apart.
String dayBucketLabel(DateTime timestamp, DateTime now, AppLocalizations l10n) {
  // Calendar days in the effective timezone: a moment is converted, a zone-less
  // (local) value is read as written; `now` is the current moment.
  final local = displayDateTime(timestamp) ?? timestamp;
  final nowFields = displayDateTime(now.toUtc()) ?? now;
  final day = DateTime(local.year, local.month, local.day);
  final today = DateTime(nowFields.year, nowFields.month, nowFields.day);
  final difference = today.difference(day).inDays;

  if (difference <= 0) return l10n.relativeTimeToday;
  if (difference == 1) return l10n.relativeTimeYesterday;
  if (difference < 7) return formatInZone(timestamp, 'EEEE');
  return formatInZone(timestamp, 'd MMMM yyyy');
}
