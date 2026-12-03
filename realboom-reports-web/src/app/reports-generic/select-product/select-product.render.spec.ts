import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { provideRouter, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { REPORTS_ROUTES } from './select-product.constants';
import { SelectProductComponent } from './select-product.component';
import { applicationsLookupStub } from '../../../testing/applications-lookup.stub';
import { RouApplicationsService } from 'rou-shared-lib';

describe('SelectProductComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<SelectProductComponent>;
  let dialogRef: { close: ReturnType<typeof vi.fn> };
  const root = () => fixture.nativeElement as HTMLElement;

  async function open(products: Array<{ productName: string; description?: string }>): Promise<void> {
    dialogRef = { close: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: RPT_DIALOG_DATA, useValue: {} },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: { getAllData: vi.fn(() => of({ success: true, message: 'ok', responseObject: products })) } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
        { provide: RouApplicationsService, useValue: applicationsLookupStub() },
      ],
    });
    fixture = TestBed.createComponent(SelectProductComponent);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
  });

  it('shows a card per product and starts a new configuration for the clicked one', async () => {
    await open([{ productName: 'Switch', description: 'd1' }, { productName: 'Wallet' }]);
    expect(root().querySelectorAll('.product-card').length).toBe(2);
    expect(root().textContent).toContain('Wallet');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    root().querySelectorAll<HTMLElement>('.product-card')[1].click();
    expect(navigate).toHaveBeenCalledWith([REPORTS_ROUTES.newConfiguration], { queryParams: { productName: 'Wallet' } });
    expect(dialogRef.close).toHaveBeenCalled();
    expect(root().querySelector('.config-link')).toBeNull();
  });

  it('offers the system configuration link when there are no products', async () => {
    await open([]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    root().querySelector<HTMLElement>('.config-link')!.click();
    expect(navigate).toHaveBeenCalledWith([REPORTS_ROUTES.newSystemConfiguration]);
    root().querySelector<HTMLElement>('i[role="button"], .close-icon')!.click();
    Array.from(root().querySelectorAll<HTMLButtonElement>('button')).find((b) => b.className.includes('btn'))!.click();
    expect(dialogRef.close).toHaveBeenCalled();
  });
});
