import { FormControl, FormGroup } from '@angular/forms';
import { BANNER_URL_PATTERN } from './banners.constants';
import { bannerWindowValidator } from './banners';

function group(startsAt: string, endsAt: string): FormGroup {
  return new FormGroup({ startsAt: new FormControl(startsAt), endsAt: new FormControl(endsAt) }, { validators: [bannerWindowValidator] });
}

describe('banner form validation', () => {
  it('accepts an empty or ordered window and rejects end <= start', () => {
    expect(group('', '').valid).toBe(true);
    expect(group('2026-11-01T10:00', '').valid).toBe(true);
    expect(group('2026-11-01T10:00', '2026-11-02T10:00').valid).toBe(true);
    expect(group('2026-11-02T10:00', '2026-11-01T10:00').hasError('endBeforeStart')).toBe(true);
    expect(group('2026-11-01T10:00', '2026-11-01T10:00').hasError('endBeforeStart')).toBe(true);
  });

  it('accepts http(s) URLs and app-relative paths only', () => {
    expect(BANNER_URL_PATTERN.test('https://cdn.example/a.png')).toBe(true);
    expect(BANNER_URL_PATTERN.test('/promo/offer')).toBe(true);
    expect(BANNER_URL_PATTERN.test('javascript:alert(1)')).toBe(false);
    expect(BANNER_URL_PATTERN.test('ftp://x')).toBe(false);
    expect(BANNER_URL_PATTERN.test('not a url')).toBe(false);
  });
});
