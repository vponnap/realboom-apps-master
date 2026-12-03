import { circleBoxPoints, isLatitude, isLongitude, polygonCentroid, roundCoordinate, roundPoint, toPolygon } from './geo-area.helpers';

describe('geo-area helpers', () => {
  it('checks latitude and longitude ranges', () => {
    expect(isLatitude(17.3)).toBe(true);
    expect(isLatitude(-90)).toBe(true);
    expect(isLatitude(91)).toBe(false);
    expect(isLatitude(Number.NaN)).toBe(false);
    expect(isLatitude('17')).toBe(false);
    expect(isLongitude(180)).toBe(true);
    expect(isLongitude(-181)).toBe(false);
    expect(isLongitude(null)).toBe(false);
  });

  it('rounds to six decimals', () => {
    expect(roundCoordinate(17.12345678)).toBe(17.123457);
    expect(roundPoint([1.0000004, 2.9999996])).toEqual([1, 3]);
  });

  it('reads polygons from arrays and JSON text, dropping bad pairs', () => {
    expect(toPolygon([[1, 2], [3, 4]])).toEqual([[1, 2], [3, 4]]);
    expect(toPolygon('[[1,2],[3,"4"]]')).toEqual([[1, 2], [3, 4]]);
    expect(toPolygon([[1], [100, 2], ['x', 2], [5, 6]])).toEqual([[5, 6]]);
    expect(toPolygon('not json')).toEqual([]);
    expect(toPolygon('   ')).toEqual([]);
    expect(toPolygon('{"a":1}')).toEqual([]);
    expect(toPolygon(null)).toEqual([]);
  });

  it('finds the centroid of points', () => {
    expect(polygonCentroid([[0, 0], [2, 0], [2, 2], [0, 2]])).toEqual([1, 1]);
    expect(polygonCentroid([])).toBeNull();
  });

  it('boxes a circle so a map can be fitted to it', () => {
    const box = circleBoxPoints([0, 0], 111.32);
    expect(box).toHaveLength(4);
    expect(box[0][0]).toBeCloseTo(1);
    expect(box[1][1]).toBeCloseTo(1);
    expect(box[2]).toEqual([-box[0][0], box[1][1]]);
    // at the pole the longitude span stays finite
    expect(Number.isFinite(circleBoxPoints([90, 0], 1)[0][1])).toBe(true);
  });
});
