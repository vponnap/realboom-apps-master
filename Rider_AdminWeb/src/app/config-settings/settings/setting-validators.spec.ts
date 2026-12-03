import { FormControl, ValidatorFn } from '@angular/forms';
import { partial } from '../../../testing/component-test.helpers';
import { SettingDefinition, ValueType } from './config-settings.models';
import { boundsOf, jsonValidator, toFormText, toPayloadValue, valueValidators } from './setting-validators';

const def = (valueType: ValueType, over: Partial<SettingDefinition> = {}): SettingDefinition =>
  partial<SettingDefinition>({ key: 'a.b', valueType, min: null, max: null, enumValues: null, unit: null, ...over });

function errorsOf(validators: ValidatorFn[], value: unknown): Record<string, unknown> {
  const control = new FormControl(value);
  return validators.reduce<Record<string, unknown>>((acc, v) => ({ ...acc, ...(v(control) ?? {}) }), {});
}

describe('setting validators', () => {
  it('reads numeric bounds and ignores blank or non-numeric ones', () => {
    expect(boundsOf(def('INT', { min: '1', max: '20' }))).toEqual({ min: 1, max: 20 });
    expect(boundsOf(def('INT', { min: '', max: 'abc' }))).toEqual({ min: null, max: null });
    expect(boundsOf(def('INT'))).toEqual({ min: null, max: null });
    expect(boundsOf(def('INT', { min: undefined as unknown as null }))).toEqual({ min: null, max: null });
  });

  it('requires a value for every type', () => {
    for (const type of ['INT', 'DURATION_SECONDS', 'DECIMAL', 'BOOLEAN', 'ENUM', 'STRING', 'JSON', 'OTHER'] as ValueType[]) {
      expect(errorsOf(valueValidators(def(type)), '')).toHaveProperty('required');
    }
  });

  it('caps the length of every value', () => {
    expect(errorsOf(valueValidators(def('STRING')), 'x'.repeat(20001))).toHaveProperty('maxlength');
  });

  it('validates integers and their range', () => {
    const v = valueValidators(def('INT', { min: '1', max: '10' }));
    expect(errorsOf(v, '5')).toEqual({});
    expect(errorsOf(v, '-3')).toHaveProperty('range', { min: 1, max: 10 });
    expect(errorsOf(v, '11')).toHaveProperty('range');
    expect(errorsOf(v, '1.5')).toHaveProperty('integer');
    expect(errorsOf(v, 'abc')).toHaveProperty('integer');
    expect(errorsOf(valueValidators(def('INT', { min: '-5' })), '-2')).toEqual({});
    expect(errorsOf(valueValidators(def('INT', { max: '3' })), '4')).toHaveProperty('range');
    expect(errorsOf(valueValidators(def('INT')), '999999')).toEqual({});
  });

  it('validates durations as non-negative whole seconds', () => {
    const v = valueValidators(def('DURATION_SECONDS', { min: '60' }));
    expect(errorsOf(v, '120')).toEqual({});
    expect(errorsOf(v, '30')).toHaveProperty('range');
    expect(errorsOf(v, '-1')).toHaveProperty('integer');
    expect(errorsOf(v, '1.5')).toHaveProperty('integer');
  });

  it('validates decimals and their range', () => {
    const v = valueValidators(def('DECIMAL', { min: '0', max: '1' }));
    expect(errorsOf(v, '0.5')).toEqual({});
    expect(errorsOf(v, '-0.5')).toHaveProperty('range');
    expect(errorsOf(v, '1.5')).toHaveProperty('range');
    expect(errorsOf(v, '.5')).toHaveProperty('number');
    expect(errorsOf(v, 'x')).toHaveProperty('number');
  });

  it('accepts only true or false for booleans', () => {
    const v = valueValidators(def('BOOLEAN'));
    expect(errorsOf(v, 'true')).toEqual({});
    expect(errorsOf(v, 'false')).toEqual({});
    expect(errorsOf(v, 'yes')).toHaveProperty('enum');
  });

  it('accepts only listed enum values, and none when the list is missing', () => {
    const v = valueValidators(def('ENUM', { enumValues: ['A', 'B'] }));
    expect(errorsOf(v, 'A')).toEqual({});
    expect(errorsOf(v, 'C')).toHaveProperty('enum');
    expect(errorsOf(valueValidators(def('ENUM')), 'A')).toHaveProperty('enum');
  });

  it('checks the length of strings against the bounds', () => {
    const v = valueValidators(def('STRING', { min: '2', max: '4' }));
    expect(errorsOf(v, 'abc')).toEqual({});
    expect(errorsOf(v, 'a')).toHaveProperty('length', { min: 2, max: 4 });
    expect(errorsOf(v, 'abcde')).toHaveProperty('length');
    expect(errorsOf(valueValidators(def('STRING')), 'anything')).toEqual({});
  });

  it('validates json text', () => {
    const v = valueValidators(def('JSON'));
    expect(errorsOf(v, '{"a":1}')).toEqual({});
    expect(errorsOf(v, '{bad')).toHaveProperty('json');
    expect(jsonValidator(new FormControl('   '))).toBeNull();
    expect(jsonValidator(new FormControl(null))).toBeNull();
    expect(jsonValidator(new FormControl('[1]'))).toBeNull();
  });

  it('treats blank and null control values as valid for the format checks', () => {
    expect(errorsOf(valueValidators(def('INT', { min: '1' })), null)).toHaveProperty('required');
    expect(errorsOf(valueValidators(def('INT', { min: '1' })), '  ')).not.toHaveProperty('range');
    expect(errorsOf(valueValidators(def('STRING', { min: '1' })), null)).toHaveProperty('length');
    expect(errorsOf(valueValidators(def('BOOLEAN')), null)).not.toHaveProperty('enum');
  });

  it('formats stored values for editing, pretty-printing json', () => {
    expect(toFormText(def('STRING'), null)).toBe('');
    expect(toFormText(def('STRING'), undefined)).toBe('');
    expect(toFormText(def('INT'), '5')).toBe('5');
    expect(toFormText(def('JSON'), '{"a":1}')).toBe('{\n  "a": 1\n}');
    expect(toFormText(def('JSON'), '{broken')).toBe('{broken');
  });

  it('converts form text to the payload value by type', () => {
    expect(toPayloadValue(def('INT'), ' 12 ')).toBe(12);
    expect(toPayloadValue(def('DURATION_SECONDS'), '30')).toBe(30);
    expect(toPayloadValue(def('DECIMAL'), '1.5')).toBe(1.5);
    expect(toPayloadValue(def('INT'), 'abc')).toBe('abc');
    expect(toPayloadValue(def('BOOLEAN'), ' TRUE ')).toBe(true);
    expect(toPayloadValue(def('BOOLEAN'), 'no')).toBe(false);
    expect(toPayloadValue(def('JSON'), ' {"a":[1]} ')).toEqual({ a: [1] });
    expect(() => toPayloadValue(def('JSON'), '{bad')).toThrow();
    expect(toPayloadValue(def('ENUM'), ' A ')).toBe('A');
    expect(toPayloadValue(def('STRING'), ' keep spaces ')).toBe(' keep spaces ');
  });
});
