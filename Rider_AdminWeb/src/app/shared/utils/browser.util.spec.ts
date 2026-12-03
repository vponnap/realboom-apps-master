import { vi } from 'vitest';
import { copyText } from './clipboard.util';
import { filenameFromContentDisposition, readBlobText, saveBlob } from './download.util';

describe('copyText', () => {
  const original = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
  const execOriginal = document.execCommand;

  afterEach(() => {
    if (original) Object.defineProperty(navigator, 'clipboard', original);
    else delete (navigator as unknown as Record<string, unknown>)['clipboard'];
    document.execCommand = execOriginal;
  });

  function setClipboard(value: unknown): void {
    Object.defineProperty(navigator, 'clipboard', { value, configurable: true });
  }

  it('uses the async clipboard when present', async () => {
    const writeText = vi.fn(() => Promise.resolve());
    setClipboard({ writeText });
    expect(await copyText('hi')).toBe(true);
    expect(writeText).toHaveBeenCalledWith('hi');
  });

  it('falls back to a hidden textarea and execCommand without a clipboard', async () => {
    setClipboard(undefined);
    document.execCommand = vi.fn(() => true);
    expect(await copyText('hi')).toBe(true);
    expect(document.execCommand).toHaveBeenCalledWith('copy');
    expect(document.querySelector('textarea')).toBeNull();
  });

  it('reports the fallback refusal', async () => {
    setClipboard(undefined);
    document.execCommand = vi.fn(() => false);
    expect(await copyText('hi')).toBe(false);
  });

  it('resolves false instead of throwing when the browser refuses', async () => {
    setClipboard({ writeText: () => Promise.reject(new Error('denied')) });
    expect(await copyText('hi')).toBe(false);
  });
});

describe('filenameFromContentDisposition', () => {
  it('returns null when absent or without a filename', () => {
    expect(filenameFromContentDisposition(null)).toBeNull();
    expect(filenameFromContentDisposition(undefined)).toBeNull();
    expect(filenameFromContentDisposition('attachment')).toBeNull();
    expect(filenameFromContentDisposition('attachment; filename=""')).toBeNull();
  });

  it('reads quoted and bare filenames', () => {
    expect(filenameFromContentDisposition('attachment; filename="a b.csv"')).toBe('a b.csv');
    expect(filenameFromContentDisposition('attachment; filename=a.csv; size=1')).toBe('a.csv');
  });

  it('reads the RFC 5987 form and decodes it, keeping raw text when it cannot', () => {
    expect(filenameFromContentDisposition("attachment; filename*=UTF-8''r%C3%A9sum%C3%A9.pdf")).toBe('résumé.pdf');
    expect(filenameFromContentDisposition("attachment; filename*=UTF-8''100%.pdf")).toBe('100%.pdf');
  });

  it('strips path separators', () => {
    expect(filenameFromContentDisposition('attachment; filename="../etc/x.csv"')).toBe('.._etc_x.csv');
  });
});

describe('saveBlob', () => {
  afterEach(() => vi.restoreAllMocks());

  it('clicks a temporary download link and revokes the object url afterwards', () => {
    vi.useFakeTimers();
    const create = vi.fn(() => 'blob:u');
    const revoke = vi.fn();
    const origCreate = URL.createObjectURL;
    const origRevoke = URL.revokeObjectURL;
    URL.createObjectURL = create;
    URL.revokeObjectURL = revoke;
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      expect(this.download).toBe('f.csv');
      expect(this.href).toBe('blob:u');
    });
    try {
      saveBlob(new Blob(['x']), 'f.csv');
      expect(click).toHaveBeenCalled();
      expect(document.querySelector('a[download]')).toBeNull();
      expect(revoke).not.toHaveBeenCalled();
      vi.runAllTimers();
      expect(revoke).toHaveBeenCalledWith('blob:u');
    } finally {
      URL.createObjectURL = origCreate;
      URL.revokeObjectURL = origRevoke;
      vi.useRealTimers();
    }
  });
});

describe('readBlobText', () => {
  it('reads with Blob.text when available', async () => {
    expect(await readBlobText(new Blob(['abc']))).toBe('abc');
  });

  it('falls back to FileReader without Blob.text', async () => {
    const blob = new Blob(['xyz']);
    Object.defineProperty(blob, 'text', { value: undefined });
    expect(await readBlobText(blob)).toBe('xyz');
  });

  it('rejects when the reader fails', async () => {
    const blob = new Blob(['xyz']);
    Object.defineProperty(blob, 'text', { value: undefined });
    const spy = vi.spyOn(FileReader.prototype, 'readAsText').mockImplementation(function (this: FileReader) {
      queueMicrotask(() => this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>));
    });
    try {
      await expect(readBlobText(blob)).rejects.toBeDefined();
    } finally {
      spy.mockRestore();
    }
  });
});
