import { describe, expect, it } from 'vitest';
import { deepDiff } from './change-requests.deep-diff';

describe('deepDiff', () => {
  it('opens JSON strings and lists only the leaves that changed', () => {
    const before = JSON.stringify({ a: { min: 4.8 }, trips: [{ n: 10, bonus: 200 }, { n: 20, bonus: 250 }] });
    const after = JSON.stringify({ a: { min: 4.8 }, trips: [{ n: 10, bonus: 100 }, { n: 20, bonus: 250 }] });
    expect(deepDiff([{ path: 'value', change: 'CHANGED', before, after }])).toEqual([
      { path: 'value.trips[0].bonus', change: 'CHANGED', before: 200, after: 100 },
    ]);
  });

  it('reports added keys and items, and keeps plain top-level rows', () => {
    expect(deepDiff([
      { path: 'action', change: 'ADDED', before: undefined, after: 'SET' },
      { path: 'v', change: 'CHANGED', before: { b: [1] }, after: { b: [1, 2] } },
    ])).toEqual([
      { path: 'action', change: 'ADDED', before: undefined, after: 'SET' },
      { path: 'v.b[1]', change: 'ADDED', before: undefined, after: 2 },
    ]);
  });
});
