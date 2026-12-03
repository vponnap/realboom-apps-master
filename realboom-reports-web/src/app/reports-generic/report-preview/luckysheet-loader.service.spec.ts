import { LUCKYSHEET_ELEMENT_ATTRIBUTE, LUCKYSHEET_SCRIPTS, LUCKYSHEET_STYLES } from './luckysheet-loader.constants';
import { LuckysheetLoaderService, LuckysheetWindow } from './luckysheet-loader.service';

function reset(): void {
  document.head.querySelectorAll(`[${LUCKYSHEET_ELEMENT_ATTRIBUTE}]`).forEach((e) => e.remove());
  delete (window as LuckysheetWindow).luckysheet;
}

describe('LuckysheetLoaderService', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    reset();
  });

  it('adds the stylesheets and the scripts in order, and resolves with the global', async () => {
    const loaded: string[] = [];
    const real = document.head.appendChild.bind(document.head);
    vi.spyOn(document.head, 'appendChild').mockImplementation(<T extends Node>(node: T): T => {
      const el = node as unknown as HTMLElement;
      if (el instanceof HTMLScriptElement) {
        loaded.push(el.src);
        if (el.src.endsWith('luckysheet.umd.js')) {
          (window as LuckysheetWindow).luckysheet = { create: vi.fn() };
        }
        queueMicrotask(() => el.onload?.(new Event('load')));
        return node;
      }
      return real(node);
    });

    const api = await new LuckysheetLoaderService().load();

    expect(api.create).toBeTypeOf('function');
    expect(loaded.map((s) => s.split('/luckysheet/')[1])).toEqual([...LUCKYSHEET_SCRIPTS]);
    const links = Array.from(document.head.querySelectorAll(`link[${LUCKYSHEET_ELEMENT_ATTRIBUTE}]`));
    expect(links.map((l) => (l as HTMLLinkElement).href.split('/luckysheet/')[1])).toEqual([...LUCKYSHEET_STYLES]);
  });

  it('reuses an already loaded global', async () => {
    const create = vi.fn();
    (window as LuckysheetWindow).luckysheet = { create };
    const api = await new LuckysheetLoaderService().load();
    expect(api.create).toBe(create);
  });

  it('rejects when a script cannot be fetched and can be retried', async () => {
    vi.spyOn(document.head, 'appendChild').mockImplementation(<T extends Node>(node: T): T => {
      const el = node as unknown as HTMLElement;
      if (el instanceof HTMLScriptElement) {
        queueMicrotask(() => el.onerror?.(new Event('error')));
      }
      return node;
    });
    const service = new LuckysheetLoaderService();
    await expect(service.load()).rejects.toThrow();
    await expect(service.load()).rejects.toThrow();
  });

  it('release removes only the stylesheets it added', () => {
    const link = document.createElement('link');
    link.setAttribute(LUCKYSHEET_ELEMENT_ATTRIBUTE, '');
    document.head.appendChild(link);
    const other = document.createElement('link');
    document.head.appendChild(other);
    new LuckysheetLoaderService().release();
    expect(document.head.contains(link)).toBe(false);
    expect(document.head.contains(other)).toBe(true);
    other.remove();
  });
});
