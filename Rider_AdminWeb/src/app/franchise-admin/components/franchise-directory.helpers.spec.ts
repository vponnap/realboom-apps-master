import { describe, expect, it } from 'vitest';
import { franchiseOptionLabel, toFranchiseOptions } from './franchise-directory.helpers';
import { FranchiseSummary } from './franchise-directory.models';

const franchise = (code: string, over: Partial<FranchiseSummary> = {}): FranchiseSummary => ({
  unitId: `id-${code}`,
  code,
  status: 'ACTIVE',
  applications: [],
  ...over,
});

describe('franchise directory helpers', () => {
  it('labels a franchise by its code alone when it is active and has no application', () => {
    expect(franchiseOptionLabel(franchise('RBM-00002'))).toBe('RBM-00002');
    expect(franchiseOptionLabel(franchise('RBM-00002', { applications: null, status: null }))).toBe('RBM-00002');
  });

  it('adds the state of a franchise that is not active, in lower case', () => {
    expect(franchiseOptionLabel(franchise('RBM-00003', { status: 'SUSPENDED' }))).toBe('RBM-00003 · suspended');
    expect(franchiseOptionLabel(franchise('RBM-00003', { status: 'closed' }))).toBe('RBM-00003 · closed');
    expect(franchiseOptionLabel(franchise('RBM-00003', { status: 'active' }))).toBe('RBM-00003');
  });

  it('adds each application with its place, at most two, then how many more', () => {
    expect(franchiseOptionLabel(franchise('RBM-00002', { applications: [{ applicationCode: 'PASUPU', locationName: 'Guntur' }] })))
      .toBe('RBM-00002 · PASUPU @ Guntur');
    expect(franchiseOptionLabel(franchise('RBM-00002', { applications: [{ applicationCode: 'A', locationName: null }, { applicationCode: 'B' }] })))
      .toBe('RBM-00002 · A, B');
    expect(franchiseOptionLabel(franchise('RBM-00002', {
      applications: [{ applicationCode: 'A' }, { applicationCode: 'B' }, { applicationCode: 'C' }, { applicationCode: 'D' }],
    }))).toBe('RBM-00002 · A, B +2');
  });

  it('ignores an application without a code', () => {
    expect(franchiseOptionLabel(franchise('RBM-00002', { applications: [{ applicationCode: '' }] }))).toBe('RBM-00002');
  });

  it('builds options ordered by code, keeping the id, and drops rows without an id or a code', () => {
    const options = toFranchiseOptions([
      franchise('RBM-00010'),
      franchise('RBM-00002', { applications: [{ applicationCode: 'PASUPU', locationName: 'Guntur' }] }),
      { unitId: '', code: 'RBM-00099' },
      { unitId: 'x', code: '' },
    ]);

    expect(options).toEqual([
      { unitId: 'id-RBM-00002', code: 'RBM-00002', label: 'RBM-00002 · PASUPU @ Guntur' },
      { unitId: 'id-RBM-00010', code: 'RBM-00010', label: 'RBM-00010' },
    ]);
  });

  it('gives no options for no list', () => {
    expect(toFranchiseOptions(null)).toEqual([]);
    expect(toFranchiseOptions(undefined)).toEqual([]);
    expect(toFranchiseOptions([])).toEqual([]);
  });
});
