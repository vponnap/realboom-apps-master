import { TestBed } from '@angular/core/testing';
import { ROU_CONFIG, RouSharedLibConfig } from './rou-common.config';
import { RouSharedLibModule } from './rou-shared-lib.module';

describe('RouSharedLibModule', () => {
  const config: RouSharedLibConfig = {
    gatewayUrl: 'http://gateway/api',
    adminApiUrl: 'http://admin/api/v1',
    currentUserId: () => 'user-1',
  };

  it('forRoot() returns the module with the app config provided under ROU_CONFIG', () => {
    const result = RouSharedLibModule.forRoot(config);
    expect(result.ngModule).toBe(RouSharedLibModule);
    expect(result.providers).toEqual([{ provide: ROU_CONFIG, useValue: config }]);
  });

  it('makes the config injectable when imported with forRoot()', () => {
    TestBed.configureTestingModule({ imports: [RouSharedLibModule.forRoot(config)] });
    const injected = TestBed.inject(ROU_CONFIG);
    expect(injected).toBe(config);
    expect(injected.currentUserId()).toBe('user-1');
  });
});
