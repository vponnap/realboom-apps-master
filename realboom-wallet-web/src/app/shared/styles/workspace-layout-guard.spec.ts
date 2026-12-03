/// <reference types="node" />
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { join, relative, sep } from 'node:path';
import {
  LAYOUT_GUARD_EXCLUDED_DIRS,
  LAYOUT_GUARD_LITERAL_MEDIA,
  LAYOUT_GUARD_RETIRED_MARKUP,
  LAYOUT_GUARD_SCALE_VARIABLES,
  LAYOUT_GUARD_SMALL_CONTROLS,
  LAYOUT_GUARD_STYLE_DIR,
} from './workspace-layout-guard.constants';

/** Files under src/app with the given extension, as [path relative to the app root, text]. */
function files(extension: string): Array<[string, string]> {
  const root = process.cwd();
  const found: Array<[string, string]> = [];
  const walk = (dir: string): void => {
    for (const name of readdirSync(dir)) {
      const full = join(dir, name);
      if (statSync(full).isDirectory()) {
        walk(full);
      } else if (name.endsWith(extension)) {
        found.push([relative(root, full).split(sep).join('/'), readFileSync(full, 'utf8')]);
      }
    }
  };
  walk(join(root, 'src', 'app'));
  return found;
}

const isScreen = (path: string): boolean => !LAYOUT_GUARD_EXCLUDED_DIRS.some((dir) => path.startsWith(dir));
const read = (path: string): string => readFileSync(join(process.cwd(), path), 'utf8');

/** The markup of every `.list-filters` bar in a template (from its opening line to its closing tag at the same indent). */
function filterBars(html: string): string[] {
  const lines = html.split(/\r?\n/);
  const bars: string[] = [];
  lines.forEach((line, i) => {
    if (!/class="list-filters\b/.test(line)) return;
    const indent = line.match(/^\s*/)?.[0] ?? '';
    const end = lines.findIndex((l, j) => j > i && (l === `${indent}</div>` || l === `${indent}</form>`));
    bars.push(lines.slice(i, end < 0 ? undefined : end + 1).join('\n'));
  });
  return bars;
}

describe('wallet workspace layout guard', { timeout: 30_000 }, () => {
  it('every screen opens with the Rider_Web page wrapper and header', () => {
    const offenders = files('.html')
      .filter(([path, html]) => isScreen(path) && html.includes('<rou-page-header'))
      .filter(([, html]) => !html.trimStart().startsWith('<div class="wk-page">'))
      .map(([path]) => path);
    expect(offenders).toEqual([]);
  });

  it('no screen uses the retired one-off layout markup', () => {
    const offenders: string[] = [];
    for (const [path, html] of files('.html').filter(([p]) => isScreen(p))) {
      for (const rule of LAYOUT_GUARD_RETIRED_MARKUP) {
        if (rule.pattern.test(html)) offenders.push(`${path}: ${rule.name} (use ${rule.use})`);
      }
    }
    expect(offenders).toEqual([]);
  });

  it('filter bars are inline `.list-filters` with theme `.input` controls', () => {
    const bars = files('.html').flatMap(([path, html]) => filterBars(html).map((bar) => [path, bar] as const));
    expect(bars.length).toBeGreaterThan(5);
    const offenders = bars.filter(([, bar]) => LAYOUT_GUARD_SMALL_CONTROLS.test(bar)).map(([path]) => path);
    expect(offenders).toEqual([]);
    for (const [, bar] of bars) {
      expect(bar).toMatch(/class="input\b/);
    }
  });

  it('screens take gaps and breakpoints from the shared scale, not their own media queries', () => {
    const offenders = files('.scss')
      .filter(([path]) => isScreen(path) && !path.startsWith(LAYOUT_GUARD_STYLE_DIR))
      .filter(([, scss]) => LAYOUT_GUARD_LITERAL_MEDIA.test(scss))
      .map(([path]) => path);
    expect(offenders).toEqual([]);
  });

  it('`.list-filters` is defined once, in the kit', () => {
    const definitions = files('.scss')
      .filter(([, scss]) => /^\s*\.list-filters\s*\{/m.test(scss))
      .map(([path]) => path);
    expect(definitions).toEqual([`${LAYOUT_GUARD_STYLE_DIR}_workspace-ui.scss`]);
  });

  it('the spacing scale emits no css and keeps every semantic gap', () => {
    const scale = read(`${LAYOUT_GUARD_STYLE_DIR}_spacing.scss`);
    expect(scale).not.toMatch(/[{}]/);
    for (const variable of LAYOUT_GUARD_SCALE_VARIABLES) {
      expect(scale).toContain(`${variable}:`);
    }
    expect(scale).toMatch(/\$touch-target:\s*44px;/);
  });

  it('the kit forwards the scale and never styles global elements, so nothing leaks into Rider_Web', () => {
    const kit = read(`${LAYOUT_GUARD_STYLE_DIR}_workspace-ui.scss`);
    expect(kit).toMatch(/@forward 'spacing';/);
    expect(kit).not.toMatch(/^\s*(?:html|body|:root)\b[^{]*\{/m);
    expect(kit).not.toMatch(/::ng-deep/);
  });
});
