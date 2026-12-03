import 'package:dio/dio.dart';
import 'package:rider_customerapp/features/home/data/home_highlights_repository.dart';
import 'package:rider_customerapp/features/home/home_constants.dart';

/// Answers the banners call from memory (no Dio timers in testWidgets' fake async zone); throws when [banners] is
/// null, like an unreachable Rider_ConfigService.
class FakeHighlightsRepository extends HomeHighlightsRepository {
  FakeHighlightsRepository({this.banners}) : super(Dio());

  final List<HomeHighlight>? banners;
  int calls = 0;

  @override
  Future<List<HomeHighlight>> fetchBanners() async {
    calls++;
    final value = banners;
    if (value == null) throw DioException(requestOptions: RequestOptions(path: '/v1/config/public/banners'));
    return value;
  }
}
