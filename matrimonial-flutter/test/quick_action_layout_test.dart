import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/home/domain/quick_action_layout.dart';

void main() {
  test('home shows four tiles on every row', () {
    expect(kQuickActionsPerRow, 4);
  });

  test('fills every row with four and leaves the remainder on the last', () {
    final rows = chunkIntoRows(List.generate(10, (i) => i), 4);
    expect(rows.map((r) => r.length), [4, 4, 2]);
    expect(rows.expand((r) => r), List.generate(10, (i) => i));
  });

  test('an exact multiple leaves no short row', () {
    expect(chunkIntoRows([1, 2, 3, 4, 5, 6, 7, 8], 4).map((r) => r.length), [
      4,
      4,
    ]);
  });

  test('fewer than a row stays one short row, and nothing gives no rows', () {
    expect(chunkIntoRows([1, 2], 4), [
      [1, 2],
    ]);
    expect(chunkIntoRows(<int>[], 4), isEmpty);
  });

  test('a row width below one is refused', () {
    expect(() => chunkIntoRows([1], 0), throwsArgumentError);
  });
}
