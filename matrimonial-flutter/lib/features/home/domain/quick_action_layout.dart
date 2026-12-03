/// How many tiles sit on each row of Home's quick-navigation grid.
const int kQuickActionsPerRow = 4;

/// Splits [items] into rows of [perRow] in their original order; only the last
/// row can be shorter. The grid pads that row so every column keeps its width.
List<List<T>> chunkIntoRows<T>(List<T> items, int perRow) {
  if (perRow < 1) {
    throw ArgumentError.value(perRow, 'perRow', 'must be at least 1');
  }
  return [
    for (var start = 0; start < items.length; start += perRow)
      items.sublist(
        start,
        start + perRow > items.length ? items.length : start + perRow,
      ),
  ];
}
