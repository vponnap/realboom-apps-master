import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { OpsBlock } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { BlocksPage } from './blocks';
import { BLOCKS_COLUMNS, BLOCKS_I18N } from './blocks.constants';

const BLOCK = {
  blockerFullName: 'Asha',
  blockerProfileId: 'p1',
  blockedFullName: 'Ravi',
  blockedProfileId: 'p2',
  createdAt: '2026-01-05T10:00:00',
} as OpsBlock;

describe('BlocksPage', () => {
  let get: ReturnType<typeof vi.fn>;
  let fixture: ComponentFixture<BlocksPage>;
  let page: BlocksPage;
  let translate: TranslateService;

  beforeEach(() => {
    get = vi.fn().mockReturnValue(of({ content: [BLOCK], last: true, totalElements: 1 }));
    TestBed.configureTestingModule({
      declarations: [BlocksPage],
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: ApiService, useValue: { get } }],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    fixture = TestBed.createComponent(BlocksPage);
    page = fixture.componentInstance;
  });

  it('loads blocks on init', () => {
    fixture.detectChanges();
    expect(get).toHaveBeenCalledWith('/ops/blocks', { page: 0, size: 20 });
    expect(page.blocks).toEqual([BLOCK]);
    expect(page.hasMore).toBe(false);
    expect(page.totalItems).toBe(1);
    expect(page.columns).toHaveLength(BLOCKS_COLUMNS.length);
  });

  it('pages and resizes', () => {
    fixture.detectChanges();
    page.goToPage(3);
    expect(get).toHaveBeenLastCalledWith('/ops/blocks', { page: 3, size: 20 });
    page.changeSize(10);
    expect(get).toHaveBeenLastCalledWith('/ops/blocks', { page: 0, size: 10 });
  });

  it('shows a translated error on failure', () => {
    get.mockReturnValue(throwError(() => new Error('x')));
    fixture.detectChanges();
    expect(page.errorMessage).toBe(`${BLOCKS_I18N}errors.load`);
    expect(page.loading).toBe(false);
  });

  it('rebuilds headings on a language change and unsubscribes on destroy', () => {
    translate.setTranslation('en', { matrimonyOps: { blocks: { columns: { blocker: 'Blocker' } } } });
    translate.use('en');
    fixture.detectChanges();
    expect(page.columns[0].label).toBe('Blocker');
    translate.setTranslation('en', { matrimonyOps: { blocks: { columns: { blocker: 'By' } } } });
    expect(page.columns[0].label).toBe('By');
    fixture.destroy();
    translate.setTranslation('en', { matrimonyOps: { blocks: { columns: { blocker: 'Late' } } } });
    expect(page.columns[0].label).toBe('By');
  });

  it('column cells show names with profile ids and a formatted date', () => {
    expect(BLOCKS_COLUMNS[0].render!(BLOCK)).toBe('Asha (p1)');
    expect(BLOCKS_COLUMNS[1].render!(BLOCK)).toBe('Ravi (p2)');
    expect(BLOCKS_COLUMNS[2].render!(BLOCK)).toBe('Jan 5, 2026');
  });
});
