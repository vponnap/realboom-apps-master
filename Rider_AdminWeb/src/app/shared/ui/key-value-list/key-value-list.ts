import { Component, Input, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { NotificationService } from '../../services/notification-service';
import { copyText } from '../../utils/clipboard.util';
import { KeyValueItem } from '../ui.constants';

/** Label/value rows for drawers and detail panes: `<app-key-value-list [items]="rows">`. */
@Component({
  selector: 'app-key-value-list',
  standalone: false,
  templateUrl: './key-value-list.html',
  styleUrl: './key-value-list.scss',
})
export class KeyValueList {
  private readonly translate = inject(TranslateService);
  private readonly notifier = inject(NotificationService);

  @Input() items: readonly KeyValueItem[] = [];

  labelOf(item: KeyValueItem): string {
    return item.labelKey ? this.translate.instant(item.labelKey) : (item.label ?? '');
  }

  hasValue(item: KeyValueItem): boolean {
    return item.value !== null && item.value !== undefined && String(item.value).trim() !== '';
  }

  async copy(item: KeyValueItem): Promise<void> {
    if (!this.hasValue(item)) return;
    const label = this.labelOf(item);
    const ok = await copyText(String(item.value));
    if (ok) this.notifier.success(this.translate.instant('adminShared.toast.copied', { label }));
    else this.notifier.error(this.translate.instant('adminShared.toast.copyFailed', { label }));
  }
}
