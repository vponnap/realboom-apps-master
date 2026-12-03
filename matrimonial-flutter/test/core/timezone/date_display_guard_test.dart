import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

import 'date_display_guard_allowlist.dart';

// Same file in all three Flutter apps. Fails when raw `DateFormat` or `.toLocal()` date display
// appears outside lib/core/timezone: use formatInZone / displayDateTime instead
// (docs/TIMEZONE_CONTRACT.md). Legitimate exceptions go in the allowlist file with a reason.

final RegExp _forbidden = RegExp(r'\bDateFormat\b|\.toLocal\(\)');

void main() {
  test('no raw DateFormat / toLocal() outside the timezone facade', () {
    final violations = <String>[];
    final root = Directory('lib');
    for (final entity in root.listSync(recursive: true)) {
      if (entity is! File || !entity.path.endsWith('.dart')) continue;
      final path = entity.path.replaceAll('\\', '/');
      if (path.startsWith('lib/core/timezone/')) continue;
      if (path.contains('/l10n/generated/') || path.endsWith('.g.dart')) continue;
      final lines = entity.readAsLinesSync();
      for (var i = 0; i < lines.length; i++) {
        final line = lines[i];
        if (line.trimLeft().startsWith('//') || line.trimLeft().startsWith('import ')) continue;
        if (_forbidden.hasMatch(line) && !dateDisplayGuardAllowlist.containsKey(path)) {
          violations.add('$path:${i + 1}: ${line.trim()}');
        }
      }
    }
    expect(
      violations,
      isEmpty,
      reason: 'Use formatInZone/displayDateTime (lib/core/timezone/app_date_time.dart), or add '
          'the file to date_display_guard_allowlist.dart with a reason.\n${violations.join('\n')}',
    );
  });

  test('allowlist entries still exist and still need an exception', () {
    final stale = <String>[];
    dateDisplayGuardAllowlist.forEach((path, reason) {
      final file = File(path);
      if (!file.existsSync() || !_forbidden.hasMatch(file.readAsStringSync())) {
        stale.add(path);
      }
      expect(reason.trim(), isNotEmpty);
    });
    expect(stale, isEmpty, reason: 'Remove stale allowlist entries: $stale');
  });
}
