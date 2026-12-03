import { describe, expect, it } from 'vitest';
import { EMPTY_VALUE } from './onboarded-users.constants';
import { answerText, displayValue, formatBytes, formatDateTime } from './onboarded-users.utils';

describe('displayValue', () => {
  it('shows a dash for empty values', () => {
    for (const empty of [null, undefined, '']) expect(displayValue(empty)).toBe(EMPTY_VALUE);
  });
  it('keeps falsy but meaningful values, stringifies primitives and serialises objects', () => {
    expect(displayValue(0)).toBe('0');
    expect(displayValue(false)).toBe('false');
    expect(displayValue('abc')).toBe('abc');
    expect(displayValue({ a: 1 })).toBe('{"a":1}');
    expect(displayValue([1, 2])).toBe('[1,2]');
  });
});

describe('answerText', () => {
  it('reads one answer, with a dash when the answer or the whole map is missing', () => {
    expect(answerText({ answers: { name: 'Asha' } }, 'name')).toBe('Asha');
    expect(answerText({ answers: { name: 'Asha' } }, 'other')).toBe(EMPTY_VALUE);
    expect(answerText({ answers: null }, 'name')).toBe(EMPTY_VALUE);
    expect(answerText({}, 'name')).toBe(EMPTY_VALUE);
  });
});

describe('formatBytes', () => {
  it('formats bytes, kilobytes and megabytes, and a dash for nothing', () => {
    expect(formatBytes(null)).toBe(EMPTY_VALUE);
    expect(formatBytes(undefined)).toBe(EMPTY_VALUE);
    expect(formatBytes(0)).toBe(EMPTY_VALUE);
    expect(formatBytes(500)).toBe('500 B');
    expect(formatBytes(1536)).toBe('1.5 KB');
    expect(formatBytes(1024 * 1024)).toBe('1.0 MB');
    expect(formatBytes(5 * 1024 * 1024 + 512 * 1024)).toBe('5.5 MB');
  });
});

describe('formatDateTime', () => {
  it('shows a dash without a date', () => {
    expect(formatDateTime(null)).toBe(EMPTY_VALUE);
    expect(formatDateTime(undefined)).toBe(EMPTY_VALUE);
    expect(formatDateTime('')).toBe(EMPTY_VALUE);
  });

  it('renders the instant in the requested zone', () => {
    const iso = '2026-03-10T20:30:00Z';
    const kolkata = formatDateTime(iso, 'Asia/Kolkata');
    const utc = formatDateTime(iso, 'UTC');
    expect(kolkata).toContain('11');
    expect(kolkata).toContain('2026');
    expect(kolkata).not.toBe(utc);
    expect(utc).toMatch(/10/);
  });
});
