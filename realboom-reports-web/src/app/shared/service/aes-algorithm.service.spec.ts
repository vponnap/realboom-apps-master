import { TestBed } from '@angular/core/testing';

import { AesAlgorithmService } from './aes-algorithm.service';

describe('AesAlgorithmService', () => {
  let service: AesAlgorithmService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(AesAlgorithmService);
  });

  it('keeps the key and its index until cleared', () => {
    service.setContext('key', 'idx');
    expect(service.getAesKey()).toBe('key');
    expect(service.getKeyIndex()).toBe('idx');
    service.clear();
    expect(service.getAesKey()).toBeNull();
    expect(service.getKeyIndex()).toBeNull();
  });

  it('decodes base64 into bytes', () => {
    expect(Array.from(service.base64ToArrayBuffer('AQID'))).toEqual([1, 2, 3]);
  });
});
