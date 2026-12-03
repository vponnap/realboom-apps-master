import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouApplicationsService, RouSharedLibModule } from 'rou-shared-lib';
import { of } from 'rxjs';
import { APIPath } from '../../shared/api-enum';
import { FileStorageInfo, SystemConfig } from '../../shared/model';
import { EmailMaskPipe } from '../../shared/pipes/email-mask.pipe';
import { MaskSecretPipe } from '../../shared/pipes/secret-mask.pipe';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { SystemConfigViewComponent } from './system-config-view.component';
import { applicationsLookupStub } from '../../../testing/applications-lookup.stub';

function storedConfig(): SystemConfig {
  const config = new SystemConfig();
  config.id = 'cfg-1';
  config.productName = 'Switch';
  config.databaseProvider = 'MONGO' as never;
  config.mailProvider = 'SMTP' as never;
  config.mailConfig.username = 'john.doe@example.com';
  config.fileStorageInfo = [
    Object.assign(new FileStorageInfo(), { provider: 'CLOUD', accessKeyId: 'AKIAIOSFODNN7EXAMPLE', region: 'ap-south-1' }),
    Object.assign(new FileStorageInfo(), { provider: 'SFTP', sftpHost: 'sftp.example.com' }),
  ];
  return config;
}

describe('SystemConfigViewComponent', () => {
  let fixture: ComponentFixture<SystemConfigViewComponent>;
  let postService: { doPostPreToken: ReturnType<typeof vi.fn>; doPostInqWithEncryption: ReturnType<typeof vi.fn> };
  let dialogRef: { close: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    localStorage.clear();
    postService = {
      doPostPreToken: vi.fn(() => of({ success: true, responseObject: { aesKey: 'k', key_index: 'idx' }, message: 'ok' })),
      doPostInqWithEncryption: vi.fn(() => of({ success: true, responseObject: storedConfig(), message: 'ok' })),
    };
    dialogRef = { close: vi.fn() };
    router = { navigate: vi.fn() };
    toaster = { success: vi.fn(), error: vi.fn() };
    TestBed.configureTestingModule({
      declarations: [SystemConfigViewComponent, MaskSecretPipe, EmailMaskPipe],
      imports: [CommonModule, TranslateModule.forRoot(), RouSharedLibModule],
      providers: [
        { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'cfg-1' } } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: postService },
        { provide: Router, useValue: router },
        { provide: ToastService, useValue: toaster },
        { provide: RouApplicationsService, useValue: applicationsLookupStub() },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    fixture = TestBed.createComponent(SystemConfigViewComponent);
  });

  afterEach(() => localStorage.clear());

  it('fetches the AES context, then the configuration, and shows only the configured providers', () => {
    fixture.detectChanges();
    const c = fixture.componentInstance;
    expect(postService.doPostPreToken).toHaveBeenCalledWith(APIPath.PRETOKENIZE_AES, { id: '' });
    expect(postService.doPostInqWithEncryption).toHaveBeenCalledWith(APIPath.SYSTEM_CONFIGURATION_INQ, 'cfg-1', 'idx');
    expect(c.config.productName).toBe('Switch');
    expect(c.hasProvider('CLOUD')).toBe(true);
    expect(c.hasProvider('SFTP')).toBe(true);
    expect(c.hasProvider('LOCAL')).toBe(false);
    expect(c.selectedFileStorageProviders.length).toBe(2);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Switch');
    expect(text).toContain('sftp.example.com');
    expect(text).not.toContain('AKIAIOSFODNN7EXAMPLE');
  });

  it('shows the friendly application name and keeps the code as the tooltip', () => {
    vi.spyOn(TestBed.inject(RouApplicationsService), 'nameOf').mockReturnValue('Switch Payments');
    fixture.detectChanges();
    const value = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('p.value[title="Switch"]');
    expect(value?.textContent?.trim()).toBe('Switch Payments');
  });

  it('masks the e-mail user name', () => {
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('jo*****e@example.com');
    expect(text).not.toContain('john.doe@example.com');
  });

  it('closes the dialog on cancel and navigates to the editor on edit', () => {
    fixture.detectChanges();
    fixture.componentInstance.cancel();
    expect(dialogRef.close).toHaveBeenCalledTimes(1);
    fixture.componentInstance.edit();
    expect(dialogRef.close).toHaveBeenCalledTimes(2);
    expect(router.navigate).toHaveBeenCalledWith(['reports/system-config/cfg-1']);
  });

  describe('Edit button follows REPORTS_SYSTEM_CONFIG_SAVE', () => {
    const editButtons = () =>
      Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('.scv-footer button')).filter((b) => b.querySelector('.bi-pen'));

    it('is shown when the privilege is granted', () => {
      localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['REPORTS_SYSTEM_CONFIG_SAVE'] }));
      fixture.detectChanges();
      expect(editButtons().length).toBe(1);
    });

    it('is hidden when the user only holds other privileges', () => {
      localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['REPORTS_SYSTEM_CONFIG_QUERY'] }));
      fixture.detectChanges();
      expect(editButtons().length).toBe(0);
      expect((fixture.nativeElement as HTMLElement).querySelectorAll('.scv-footer button').length).toBe(1);
    });
  });
});
