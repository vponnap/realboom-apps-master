import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { provideRouter, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { of } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { ReportsCustomFieldConfigViewComponent } from './reports-custom-field-config-view.component';

const CONFIG = {
  id: 'C1',
  productName: 'Switch',
  customFieldConfigData: [
    { sourceCollection: 'orders', fields: [{ fieldName: 'amt', headerName: 'Amount', dataType: 'DECIMAL', sensitive: true }, { fieldName: 'dt', headerName: 'Created', dataType: 'DATE', sensitive: false }] },
    { sourceCollection: 'users', fields: [{ fieldName: 'nm', headerName: 'Name', dataType: 'STRING' }] },
  ],
};

describe('ReportsCustomFieldConfigViewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<ReportsCustomFieldConfigViewComponent>;
  let dialogRef: { close: ReturnType<typeof vi.fn> };
  const root = () => fixture.nativeElement as HTMLElement;

  async function open(privileges: string[] = Object.values(REPORTS_PRIVILEGES)): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    dialogRef = { close: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'C1' } } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: { doPostInq: vi.fn(() => of({ success: true, message: 'ok', responseObject: structuredClone(CONFIG) })) } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    });
    fixture = TestBed.createComponent(ReportsCustomFieldConfigViewComponent);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('lists every collection with its fields', async () => {
    await open();
    const text = root().textContent ?? '';
    ['orders', 'users', 'Amount', 'Created', 'Name'].forEach((t) => expect(text).toContain(t));
    expect(root().querySelectorAll('.collection-block').length).toBe(3);
  });

  it('edit opens the form of the configuration when the update privilege is held', async () => {
    await open();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    root().querySelector<HTMLElement>('.close-icon')!.click();
    expect(dialogRef.close).toHaveBeenCalledTimes(1);
    root().querySelector<HTMLButtonElement>('button.btn-primary')!.click();
    expect(navigate).toHaveBeenCalledWith(['reports/reports-custom-fields/C1']);
  });

  it('hides the edit button without the update privilege and lets the user cancel', async () => {
    await open([REPORTS_PRIVILEGES.customFieldQuery]);
    expect(root().querySelector('button.btn-primary')).toBeNull();
    Array.from(root().querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.includes('cancel'))!.click();
    expect(dialogRef.close).toHaveBeenCalled();
  });
});
