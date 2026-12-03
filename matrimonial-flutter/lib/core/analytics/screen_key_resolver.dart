import 'analytics_constants.dart';
import 'screen_keys.dart';

/// Turns a route (template and/or concrete location) into an audit screen key.
class ScreenKeyResolver {
  ScreenKeyResolver._();

  static final RegExp _invalidChars = RegExp(r'[^a-z0-9_-]');
  static final RegExp _idLike = RegExp(r'^(?=.*[0-9])[0-9a-f-]{6,}$');

  /// Mapped key for [routeTemplate] when known, else `matrimony.` plus a sanitised
  /// dotted form of [path] (ids become `id`, so no id ever lands in a key).
  static String resolve({
    String? routeTemplate,
    required String path,
    Map<String, String> routeKeys = screenKeyByRoute,
  }) {
    final mapped = routeTemplate == null ? null : routeKeys[routeTemplate];
    if (mapped != null &&
        AnalyticsConstants.screenKeyPattern.hasMatch(mapped)) {
      return mapped;
    }
    return _withFeature(sanitizePath(path));
  }

  /// An unmapped route still reports, under the app's `matrimony.` feature.
  static String _withFeature(String key) {
    var full = '$feature.$key';
    if (full.length > AnalyticsConstants.maxKeyLength) {
      full = full.substring(0, AnalyticsConstants.maxKeyLength);
    }
    while (full.endsWith('.')) {
      full = full.substring(0, full.length - 1);
    }
    return full;
  }

  static const String feature = 'matrimony';

  /// `/Foo/bar baz/123456` -> `foo.bar_baz.id`. Always matches the server's key pattern.
  static String sanitizePath(String path) {
    var p = path;
    final cut = p.indexOf(RegExp(r'[?#]'));
    if (cut >= 0) p = p.substring(0, cut);
    final segments = <String>[];
    for (final raw in p.toLowerCase().split('/')) {
      if (raw.isEmpty) continue;
      final seg = raw.replaceAll(_invalidChars, '_');
      segments.add(
        _idLike.hasMatch(seg) || RegExp(r'^[0-9]+$').hasMatch(seg) ? 'id' : seg,
      );
    }
    var key = segments.isEmpty ? 'root' : segments.join('.');
    if (!RegExp(r'^[a-z]').hasMatch(key)) key = 'screen.$key';
    if (key.length > AnalyticsConstants.maxKeyLength) {
      key = key.substring(0, AnalyticsConstants.maxKeyLength);
    }
    while (key.endsWith('.')) {
      key = key.substring(0, key.length - 1);
    }
    return key;
  }
}
