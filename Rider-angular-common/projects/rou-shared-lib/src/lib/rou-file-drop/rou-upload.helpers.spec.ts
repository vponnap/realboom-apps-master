import { rouFileProblem, rouUploadLimits, rouUploadTextsFrom } from './rou-upload.helpers';
import { ROU_UPLOAD_TEXT_PARAMS } from './rou-upload.constants';
import { ROU_UPLOAD_DEFAULT_TEXTS, RouUploadTexts } from './rou-upload.texts';

function file(name: string, type: string, size: number): File {
  return new File(['x'.repeat(size)], name, { type });
}

describe('rou-upload helpers', () => {
  describe('rouUploadTextsFrom', () => {
    it('reads <prefix>.<member> with no params for plain texts', () => {
      const lookup = vi.fn((key: string) => `T(${key})`);
      const texts = rouUploadTextsFrom(lookup, 'shared.upload');
      expect(texts.chooseOne()).toBe('T(shared.upload.chooseOne)');
      expect(lookup).toHaveBeenCalledWith('shared.upload.chooseOne');
    });

    it('passes arguments as the named params', () => {
      const lookup = vi.fn((key: string, params?: Record<string, unknown>) => `${key}:${JSON.stringify(params)}`);
      const texts = rouUploadTextsFrom(lookup, 'p');
      expect(texts.tooLargeNamed('a.pdf', 5)).toBe('p.tooLargeNamed:{"name":"a.pdf","max":5}');
      expect(texts.limits('CSV', 10)).toBe('p.limits:{"hints":"CSV","max":10}');
    });

    it('covers every member of the default texts', () => {
      const texts = rouUploadTextsFrom((key) => key, 'k');
      for (const member of Object.keys(ROU_UPLOAD_DEFAULT_TEXTS) as (keyof RouUploadTexts)[]) {
        const args = (ROU_UPLOAD_TEXT_PARAMS[member] ?? []).map(() => 'x');
        expect((texts[member] as (...a: unknown[]) => string)(...args)).toBe(`k.${member}`);
      }
    });

    it('every param list matches the default text arity', () => {
      for (const member of Object.keys(ROU_UPLOAD_DEFAULT_TEXTS) as (keyof RouUploadTexts)[]) {
        expect(ROU_UPLOAD_DEFAULT_TEXTS[member].length).toBe((ROU_UPLOAD_TEXT_PARAMS[member] ?? []).length);
      }
    });
  });

  describe('rouFileProblem', () => {
    const rules = { accept: '.pdf', hints: 'PDF', maxSizeMB: 0.001, minBytes: 50 };

    it('accepts a good file', () => {
      expect(rouFileProblem(file('a.pdf', 'application/pdf', 100), rules, ROU_UPLOAD_DEFAULT_TEXTS)).toBeNull();
    });

    it('names the first rule broken', () => {
      expect(rouFileProblem(file('a.txt', 'text/plain', 100), rules, ROU_UPLOAD_DEFAULT_TEXTS)).toBe('Please upload PDF files.');
      expect(rouFileProblem(file('a.pdf', 'application/pdf', 10), rules, ROU_UPLOAD_DEFAULT_TEXTS)).toBe('File is too small (minimum 50 bytes).');
      expect(rouFileProblem(file('a.pdf', 'application/pdf', 5000), rules, ROU_UPLOAD_DEFAULT_TEXTS)).toBe('File exceeds the 0.001 MB limit.');
    });

    it('has no limits when they are zero', () => {
      const open = { accept: '', hints: '', maxSizeMB: 0, minBytes: 0 };
      expect(rouFileProblem(file('a.bin', '', 1), open, ROU_UPLOAD_DEFAULT_TEXTS)).toBeNull();
    });
  });

  describe('rouUploadLimits', () => {
    it('combines types and size, per file when asked', () => {
      expect(rouUploadLimits('PDF', 5, ROU_UPLOAD_DEFAULT_TEXTS)).toBe('PDF · up to 5 MB');
      expect(rouUploadLimits('PDF', 5, ROU_UPLOAD_DEFAULT_TEXTS, true)).toBe('PDF · up to 5 MB each');
    });

    it('falls back to the types or the size alone', () => {
      expect(rouUploadLimits('PDF', 0, ROU_UPLOAD_DEFAULT_TEXTS)).toBe('PDF');
      expect(rouUploadLimits('', 5, ROU_UPLOAD_DEFAULT_TEXTS)).toBe('Up to 5 MB');
      expect(rouUploadLimits('', 0, ROU_UPLOAD_DEFAULT_TEXTS)).toBe('');
    });
  });
});
