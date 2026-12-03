import { ApplicationRef, Component, inject } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { RptDialogService } from './rpt-dialog.service';
import { RPT_DIALOG_DATA, RptDialogRef } from './rpt-dialog.types';

@Component({ selector: 'rpt-test-dialog', template: '<p class="msg">{{ data.msg }}</p>' })
class TestDialog {
  data = inject(RPT_DIALOG_DATA) as { msg: string };
  ref = inject(RptDialogRef);
}

describe('RptDialogService', () => {
  let service: RptDialogService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(RptDialogService);
  });

  afterEach(() => document.querySelectorAll('.cdk-overlay-container').forEach(e => e.remove()));

  it('renders the component with its data inside the dialog pane', () => {
    service.open(TestDialog, { data: { msg: 'hello' }, panelClass: 'extra' });
    TestBed.inject(ApplicationRef).tick();
    const pane = document.querySelector('.rpt-dialog-pane');
    expect(pane).not.toBeNull();
    expect(pane?.classList).toContain('extra');
    expect(pane?.querySelector('.msg')?.textContent).toBe('hello');
  });

  it('emits the result once and removes the pane when closed', () => {
    const ref = service.open<TestDialog, unknown, string>(TestDialog, { data: { msg: 'x' } });
    const results: (string | undefined)[] = [];
    ref.afterClosed().subscribe(r => results.push(r));
    ref.close('done');
    ref.close('again');
    expect(results).toEqual(['done']);
    expect(document.querySelector('.rpt-dialog-pane')).toBeNull();
  });

  it('closes on backdrop click unless disableClose is set', () => {
    const closable = service.open(TestDialog, { data: { msg: 'a' } });
    const closed = vi.fn();
    closable.afterClosed().subscribe(closed);
    (document.querySelector('.rpt-dialog-backdrop') as HTMLElement).click();
    expect(closed).toHaveBeenCalled();

    const locked = service.open(TestDialog, { data: { msg: 'b' }, disableClose: true });
    const lockedClosed = vi.fn();
    locked.afterClosed().subscribe(lockedClosed);
    (document.querySelector('.rpt-dialog-backdrop') as HTMLElement).click();
    expect(lockedClosed).not.toHaveBeenCalled();
  });

  it('docks the pane to the end edge when requested', () => {
    service.open(TestDialog, { data: { msg: 'c' }, dockEnd: true });
    expect(document.querySelector('.rpt-dialog-pane')?.classList).toContain('rpt-dialog-pane--end');
  });
});
