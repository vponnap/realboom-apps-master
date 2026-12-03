import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { provideRouter, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { FileStorageInfo, SystemConfig } from '../../shared/model';
import { AesAlgorithmService } from '../../shared/service/aes-algorithm.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { SystemConfigViewComponent } from './system-config-view.component';
import { applicationsLookupStub } from '../../../testing/applications-lookup.stub';
import { RouApplicationsService } from 'rou-shared-lib';

type Spy = ReturnType<typeof vi.fn>;

function stored(storage: Array<Partial<FileStorageInfo>>, mail: Partial<SystemConfig['mailConfig']> = {}): SystemConfig {
  const config = new SystemConfig();
  config.id = 'cfg-1';
  config.productName = 'Switch';
  config.mailProvider = 'SMTP' as never;
  Object.assign(config.mailConfig, { fromEmail: 'noreply@example.com', username: 'robert@example.com', password: 'secret', ...mail });
  config.fileStorageInfo = storage.map((s) => Object.assign(new FileStorageInfo(), s));
  return config;
}

describe('SystemConfigViewComponent (all providers)', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<SystemConfigViewComponent>;
  let c: SystemConfigViewComponent;
  let post: Record<'doPostPreToken' | 'doPostInqWithEncryption', Spy>;
  let toaster: { success: Spy; error: Spy };
  let dialogRef: { close: Spy };
  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';

  async function open(config: SystemConfig, privileges: string[] = Object.values(REPORTS_PRIVILEGES)): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    post = {
      doPostPreToken: vi.fn(() => of({ success: true, responseObject: { aesKey: 'k', key_index: 'idx' }, message: 'ok' })),
      doPostInqWithEncryption: vi.fn(() => of({ success: true, responseObject: config, message: 'ok' })),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    dialogRef = { close: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'cfg-1' } } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: RouApplicationsService, useValue: applicationsLookupStub() },
      ],
    });
    fixture = TestBed.createComponent(SystemConfigViewComponent);
    c = fixture.componentInstance;
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.inject(AesAlgorithmService).clear();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('shows the cloud, local and SFTP cards with their details and the masked secrets', async () => {
    await open(
      stored(
        [
          { provider: 'CLOUD', region: 'ap-south-1', bucketName: 'bkt', accessKeyId: 'AKIAEXAMPLE', secretKey: 'topsecret' },
          { provider: 'LOCAL' },
          { provider: 'MOUNT', mountPath: '/data/reports' },
          { provider: 'SFTP', sftpHost: 'sftp.example.com', sftpPort: 22, sftpUser: 'svc', sftpPassword: 'pw123', remoteDir: '/in' },
        ],
        { host: 'smtp.example.com', port: 587, url: 'https://mail.example.com' },
      ),
    );
    ['ap-south-1', 'bkt', '/data/reports', 'sftp.example.com', '22', 'svc', '/in', 'smtp.example.com', '587', 'https://mail.example.com', 'noreply@example.com'].forEach((t) => expect(text()).toContain(t));
    expect(text()).not.toContain('pw123');
    expect(text()).not.toContain('topsecret');
    expect(text()).toContain('•••••');
    expect(text()).toContain('ro***t@example.com');
    expect(root().querySelectorAll('.scv-provider').length).toBe(3);
    expect(c.isCloudStorageVerified).toBe(true);
    expect(c.isSFTPStorageVerified).toBe(true);
  });

  it('does not show provider cards or mail endpoints that are not configured', async () => {
    await open(stored([{ provider: 'SFTP', sftpHost: 'h' }]));
    expect(root().querySelectorAll('.scv-provider').length).toBe(1);
    expect(text()).not.toContain('smtp.example.com');
  });

  it('skips a stored provider without a card (the on-premise MOUNT key) instead of failing', async () => {
    await open(stored([{ provider: 'CLOUD', region: 'r' }, { provider: 'MOUNT', mountPath: '/m' }]));
    expect(c.selectedFileStorageProviders.map((p) => p.key)).toEqual(['CLOUD']);
    expect(c.mount.mountPath).toBe('/m');
    expect(toaster.success).toHaveBeenCalled();
  });

  it('toggles a provider on and off and flags an empty selection', async () => {
    await open(stored([]));
    expect(c.isSelected('CLOUD')).toBe(false);
    c.toggleFileStorageProvider({ key: 'CLOUD' });
    expect(c.isSelected('CLOUD')).toBe(true);
    c.toggleFileStorageProvider({ key: 'CLOUD' });
    expect(c.isStorageProvider).toBe(true);
    c.selectMailProvider('');
    expect(c.isMailProvider).toBe(true);
    c.selectMailProvider('SMTP');
    expect(c.isMailProvider).toBe(false);
  });

  it('reports a refused or failed key request and a refused or failed inquiry', async () => {
    await open(stored([]));
    post.doPostPreToken.mockReturnValue(of({ success: false, message: 'refused' }));
    c.getAesKey('cfg-1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
    post.doPostPreToken.mockReturnValue(throwError(() => ({ errorMessage: 'key down' })));
    c.getAesKey('cfg-1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'key down');
    post.doPostInqWithEncryption.mockReturnValue(of({ success: false, message: 'gone' }));
    c.view('cfg-1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'gone');
    post.doPostInqWithEncryption.mockReturnValue(throwError(() => ({ errorMessage: 'inq down' })));
    c.view('cfg-1');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'inq down');
    expect(c.isLoading).toBe(false);
  });

  it('only refreshes the view when opened without an id and does not inquire without a key index', async () => {
    await open(stored([]));
    post.doPostInqWithEncryption.mockClear();
    c.getAesKey('');
    expect(post.doPostInqWithEncryption).not.toHaveBeenCalled();
    TestBed.inject(AesAlgorithmService).clear();
    c.view('cfg-1');
    expect(post.doPostInqWithEncryption).not.toHaveBeenCalled();
  });

  it('cancel and edit close the dialog, edit opens the form, and the edit button needs the update privilege', async () => {
    await open(stored([]));
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    c.cancel();
    expect(dialogRef.close).toHaveBeenCalledTimes(1);
    c.edit();
    expect(navigate).toHaveBeenCalledWith(['reports/system-config/cfg-1']);
    fixture.destroy();
    TestBed.resetTestingModule();
    await open(stored([]), [REPORTS_PRIVILEGES.systemConfigQuery]);
    expect(root().querySelector('.scv-footer button .bi-pen')).toBeNull();
  });
});
