import { describe, expect, it } from 'vitest';
import { rouReadSetting } from './rou-app-setting';

describe('rouReadSetting', () => {
  it('returns a fixed value, trimmed', () => {
    expect(rouReadSetting(' AED ', 'INR')).toBe('AED');
  });

  it('calls a function each time, so a value known later is picked up', () => {
    let current: string | null = null;
    const setting = () => current;
    expect(rouReadSetting(setting, 'INR')).toBe('INR');
    current = 'USD';
    expect(rouReadSetting(setting, 'INR')).toBe('USD');
  });

  it('falls back when the setting is missing or blank', () => {
    expect(rouReadSetting(null, 'IN')).toBe('IN');
    expect(rouReadSetting(undefined, 'IN')).toBe('IN');
    expect(rouReadSetting('  ', 'IN')).toBe('IN');
    expect(rouReadSetting(() => undefined, 'IN')).toBe('IN');
  });
});
