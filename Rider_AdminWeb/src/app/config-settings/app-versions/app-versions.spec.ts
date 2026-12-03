import { FormControl, FormGroup } from '@angular/forms';
import { minAboveLatestValidator } from './app-versions';

function group(min: string, latest: string): FormGroup {
  return new FormGroup({ minVersion: new FormControl(min), latestVersion: new FormControl(latest) }, { validators: [minAboveLatestValidator] });
}

describe('app version form validation', () => {
  it('rejects a minimum above the latest and accepts equal or lower', () => {
    expect(group('2.0.0', '2.4.1').valid).toBe(true);
    expect(group('2.4.1', '2.4.1').valid).toBe(true);
    expect(group('2.10.0', '2.9.0').hasError('minAboveLatest')).toBe(true);
  });

  it('leaves malformed versions to the field pattern validators', () => {
    expect(group('abc', '2.0.0').hasError('minAboveLatest')).toBe(false);
    expect(group('', '').hasError('minAboveLatest')).toBe(false);
  });
});
