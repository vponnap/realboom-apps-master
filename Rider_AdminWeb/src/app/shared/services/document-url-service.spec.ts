import { environment } from '../../../environments/environment';
import { DocumentUrlService } from './document-url-service';

describe('DocumentUrlService', () => {
  const service = new DocumentUrlService();

  it('returns an empty string for nothing', () => {
    expect(service.resolve(null)).toBe('');
    expect(service.resolve(undefined)).toBe('');
    expect(service.resolve('')).toBe('');
  });

  it('keeps absolute, blob and data urls', () => {
    expect(service.resolve('https://x.y/a.png')).toBe('https://x.y/a.png');
    expect(service.resolve('HTTP://x.y/a.png')).toBe('HTTP://x.y/a.png');
    expect(service.resolve('blob:abc')).toBe('blob:abc');
    expect(service.resolve('data:image/png;base64,AA')).toBe('data:image/png;base64,AA');
  });

  it('prefixes document paths with the api url', () => {
    expect(service.resolve('/documents/1')).toBe(`${environment.apiUrl}/documents/1`);
    expect(service.resolve('documents/1')).toBe(`${environment.apiUrl}/documents/1`);
  });

  it('leaves other relative paths alone', () => {
    expect(service.resolve('assets/a.png')).toBe('assets/a.png');
  });
});
