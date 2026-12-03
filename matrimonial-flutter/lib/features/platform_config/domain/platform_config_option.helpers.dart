import 'platform_config_option.dart';

/// The options to offer under [parent] (a city's state, a state's country).
///
/// With no parent chosen, or when nothing is listed under it, every option is
/// offered, so a free-typed state never leaves the city picker empty.
List<PlatformConfigOption> optionsUnder(
  List<PlatformConfigOption> options,
  String? parent,
) {
  final wanted = parent?.trim().toLowerCase() ?? '';
  if (wanted.isEmpty) return options;
  final narrowed = options
      .where((o) => (o.parentValue ?? '').trim().toLowerCase() == wanted)
      .toList();
  return narrowed.isEmpty ? options : narrowed;
}

/// The distinct values of several lists merged, ordered as the server ordered each.
List<String> mergedValues(Iterable<List<PlatformConfigOption>> lists) {
  final seen = <String>{};
  return [
    for (final list in lists)
      for (final option in list)
        if (option.active && seen.add(option.value.toLowerCase())) option.value,
  ];
}
