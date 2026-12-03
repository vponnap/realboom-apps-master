import * as endpoints from './api-endpoints';

type PathBuilder = (...args: string[]) => string;

describe('api endpoint catalogue', () => {
  const classes = Object.entries(endpoints).filter(([, value]) => typeof value === 'function') as unknown as [string, Record<string, unknown>][];

  it('exposes endpoint classes', () => {
    expect(classes.length).toBeGreaterThan(5);
  });

  for (const [className, cls] of classes) {
    it(`${className}: every path is absolute and carries the ids it is given`, () => {
      const names = Object.getOwnPropertyNames(cls).filter((n) => typeof cls[n] === 'function' && n !== 'constructor');
      expect(names.length).toBeGreaterThan(0);
      for (const name of names) {
        const build = (cls[name] as PathBuilder).bind(cls);
        const arity = (cls[name] as PathBuilder).length;
        const ids = Array.from({ length: arity }, (_, i) => `ID${i + 1}`);
        const path = build(...ids);
        expect(path.startsWith('/')).toBe(true);
        for (const id of ids) expect(path).toContain(id);
      }
    });
  }
});
