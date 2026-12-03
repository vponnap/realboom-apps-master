import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'app_map.dart';

/// Turns a configured [AppMap] into the widget a screen shows. The app shows the map itself; widget tests override
/// this with a probe so no tiles are fetched and no platform view is needed, while still seeing every marker and line.
typedef AppMapBuilder = Widget Function(AppMap map);

final appMapBuilderProvider = Provider<AppMapBuilder>((ref) => (map) => map);
