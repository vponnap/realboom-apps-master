import { EmailMaskPipe } from './email-mask.pipe';
import { JsonBeautifyPipe } from './json-beautify.pipe';
import { MaskSecretPipe } from './secret-mask.pipe';

describe('JsonBeautifyPipe', () => {
  const pipe = new JsonBeautifyPipe();

  it('indents JSON and prepares it for HTML (non-breaking spaces and line breaks)', () => {
    const out = pipe.transform('{"a":{"b":1}}') as string;
    expect(out).toContain('<br/>');
    expect(out).toContain('&nbsp;&nbsp;&nbsp;&nbsp;"a"');
    expect(out.startsWith('{<br/>')).toBe(true);
  });

  it('returns text that is not JSON unchanged', () => {
    expect(pipe.transform('plain text')).toBe('plain text');
    expect(pipe.transform(undefined)).toBeUndefined();
  });
});

describe('EmailMaskPipe', () => {
  const pipe = new EmailMaskPipe();

  it('masks the middle of the user part when asked to', () => {
    expect(pipe.transform('john.doe@example.com', true)).toBe('jo*****e@example.com');
    expect(pipe.transform('ab@x.org', true)).toBe('ab@x.org');
  });

  it('shows the address as it is when masking is off and nothing for an empty value', () => {
    expect(pipe.transform('john.doe@example.com', false)).toBe('john.doe@example.com');
    expect(pipe.transform('', true)).toBeUndefined();
  });
});

describe('MaskSecretPipe', () => {
  const pipe = new MaskSecretPipe();

  it('replaces every character by a bullet and shows nothing for an empty secret', () => {
    expect(pipe.transform('abc123')).toBe('••••••');
    expect(pipe.transform('')).toBe('');
    expect(pipe.transform(null)).toBe('');
    expect(pipe.transform(undefined)).toBe('');
  });
});
