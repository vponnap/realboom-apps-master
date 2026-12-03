import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../data/platform_config_repository.dart';
import '../domain/platform_config_option.dart';

part 'platform_config_provider.g.dart';

@riverpod
Future<List<PlatformConfigOption>> platformConfigOptions(
  Ref ref,
  PlatformConfigCategory category,
) {
  return ref
      .watch(platformConfigRepositoryProvider)
      .getOptions(category)
      .then((p) => p.items);
}
