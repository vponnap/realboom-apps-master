import { partial } from '../../../testing/component-test.helpers';
import { JSON_PREVIEW_MAX } from './config-settings.constants';
import { SettingDefinition, ValueType } from './config-settings.models';
import { constraintOf, formatDuration, formatValue, humanizeKey } from './setting-value.formatter';

const def = (valueType: ValueType, over: Partial<SettingDefinition> = {}): SettingDefinition =>
  partial<SettingDefinition>({ key: 'a.b', valueType, min: null, max: null, enumValues: null, unit: null, ...over });

describe('setting value formatter', () => {
  it('formats durations', () => {
    expect(formatDuration(0)).toBe('0s');
    expect(formatDuration(45)).toBe('45s');
    expect(formatDuration(60)).toBe('1m');
    expect(formatDuration(3600)).toBe('1h');
    expect(formatDuration(5400)).toBe('1h 30m');
    expect(formatDuration(3661)).toBe('1h 1m 1s');
    expect(formatDuration(-5)).toBe('-5');
    expect(formatDuration(Number.NaN)).toBe('NaN');
    expect(formatDuration(Infinity)).toBe('Infinity');
  });

  it('returns an empty value for missing text', () => {
    for (const raw of [null, undefined, '']) {
      expect(formatValue(def('INT'), raw)).toEqual({ textKey: null, text: '', unit: null });
    }
  });

  it('formats booleans through translation keys', () => {
    expect(formatValue(def('BOOLEAN'), ' TRUE ')).toEqual({ textKey: 'adminConfigSettings.value.enabled', text: ' TRUE ', unit: null });
    expect(formatValue(def('BOOLEAN'), 'false').textKey).toBe('adminConfigSettings.value.disabled');
  });

  it('formats durations with the human text above a minute and the unit fallback', () => {
    expect(formatValue(def('DURATION_SECONDS'), '90')).toEqual({ textKey: null, text: '90 (1m 30s)', unit: 's' });
    expect(formatValue(def('DURATION_SECONDS'), '30')).toEqual({ textKey: null, text: '30', unit: 's' });
    expect(formatValue(def('DURATION_SECONDS'), 'abc').text).toBe('abc');
    expect(formatValue(def('DURATION_SECONDS', { unit: 'sec' }), '30').unit).toBe('sec');
  });

  it('collapses whitespace in json and truncates long previews', () => {
    expect(formatValue(def('JSON'), '{\n  "a":   1\n}').text).toBe('{ "a": 1 }');
    const long = `{"k":"${'x'.repeat(JSON_PREVIEW_MAX + 10)}"}`;
    const out = formatValue(def('JSON', { unit: 'u' }), long);
    expect(out.text.endsWith('…')).toBe(true);
    expect(out.text).toHaveLength(JSON_PREVIEW_MAX + 1);
    expect(out.unit).toBe('u');
  });

  it('shows other types as they are with the unit', () => {
    expect(formatValue(def('INT', { unit: 'km' }), '5')).toEqual({ textKey: null, text: '5', unit: 'km' });
    expect(formatValue(def('STRING'), 'hi')).toEqual({ textKey: null, text: 'hi', unit: null });
  });

  it('describes constraints per type', () => {
    expect(constraintOf(def('ENUM', { enumValues: ['A', 'B'] }))).toEqual({ key: 'adminConfigSettings.constraint.oneOf', params: { values: 'A, B' } });
    expect(constraintOf(def('ENUM', { enumValues: [] }))).toBeNull();
    expect(constraintOf(def('ENUM'))).toBeNull();
    expect(constraintOf(def('STRING', { min: '1', max: '5' }))).toEqual({ key: 'adminConfigSettings.constraint.length', params: { min: '1', max: '5' } });
    expect(constraintOf(def('STRING', { max: '5' }))?.params).toEqual({ min: '0', max: '5' });
    expect(constraintOf(def('STRING', { min: '2' }))?.params).toEqual({ min: '2', max: '∞' });
    expect(constraintOf(def('STRING'))).toBeNull();
    expect(constraintOf(def('BOOLEAN', { min: '1' }))).toBeNull();
    expect(constraintOf(def('JSON', { min: '1' }))).toBeNull();
    expect(constraintOf(def('INT', { min: '1', max: '9', unit: 'km' }))).toEqual({ key: 'adminConfigSettings.constraint.range', params: { min: '1', max: '9', unit: 'km' } });
    expect(constraintOf(def('INT', { max: '9' }))?.params).toEqual({ min: '−∞', max: '9', unit: '' });
    expect(constraintOf(def('DECIMAL', { min: '1' }))?.params).toEqual({ min: '1', max: '∞', unit: '' });
    expect(constraintOf(def('INT'))).toBeNull();
  });

  it('humanizes the last key segment', () => {
    expect(humanizeKey('dispatch.acceptanceRateInfluenceKm')).toBe('Acceptance rate influence km');
    expect(humanizeKey('snake_case-name')).toBe('Snake case name');
    expect(humanizeKey('HTTPServer')).toBe('Http server');
    expect(humanizeKey('plain')).toBe('Plain');
    expect(humanizeKey('trailing.')).toBe('trailing.');
    expect(humanizeKey('')).toBe('');
  });
});
