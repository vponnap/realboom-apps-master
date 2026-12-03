import { TestBed } from '@angular/core/testing';
import { RouterModule } from '@angular/router';
import { describe, expect, it, vi } from 'vitest';

import { OPS_STYLE_SCOPE_CLASS } from '../shared/ops-style-scope.constants';
import { OpsI18nService } from '../shared/services/ops-i18n-service';
import { MatrimonyShell } from './matrimony-shell';

describe('MatrimonyShell', () => {
  it('starts the portal translations and wraps the routed screen in the style scope class', () => {
    const start = vi.fn().mockResolvedValue(undefined);
    TestBed.configureTestingModule({
      declarations: [MatrimonyShell],
      imports: [RouterModule.forRoot([])],
      providers: [{ provide: OpsI18nService, useValue: { start } }],
    });
    const fixture = TestBed.createComponent(MatrimonyShell);
    fixture.detectChanges();
    expect(start).toHaveBeenCalledTimes(1);
    const root: HTMLElement = fixture.nativeElement.firstElementChild;
    expect(root.classList.contains(OPS_STYLE_SCOPE_CLASS)).toBe(true);
    expect(root.querySelector('router-outlet')).not.toBeNull();
  });
});
