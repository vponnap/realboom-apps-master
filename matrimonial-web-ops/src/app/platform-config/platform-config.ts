import { Component, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import { ConfigCategory, Page, PlatformConfigOption } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { translationChanges } from '../shared/utils/translation-changes';
import {
  CONFIG_CATEGORIES,
  CONFIG_DEFAULT_CATEGORY,
  CONFIG_DEFAULT_DISPLAY_ORDER,
  CONFIG_I18N,
  CONFIG_PARENT_CATEGORY,
  CONFIG_PARENT_PAGE_SIZE,
  PLATFORM_CONFIG_PRIVILEGES,
  buildConfigOptionsColumns,
} from './platform-config.constants';

@Component({
  selector: 'app-platform-config',
  standalone: false,
  templateUrl: './platform-config.html',
  styleUrl: './platform-config.scss',
})
export class PlatformConfig implements OnInit {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  /** Privilege codes the template gates each change action with. */
  readonly privileges = PLATFORM_CONFIG_PRIVILEGES;

  readonly categories = CONFIG_CATEGORIES;
  readonly emptyMessageKey = CONFIG_I18N.emptyMessage;
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;
  columns = this.buildColumns();

  activeCategory: ConfigCategory = CONFIG_DEFAULT_CATEGORY;

  options: PlatformConfigOption[] = [];
  loading = false;
  /** True when the last load failed; the table shows the translated load-failed text. */
  loadFailed = false;
  togglingId: string | null = null;

  page = 0;
  size = 10;
  hasMore = false;
  totalItems = 0;

  newValue = '';
  /** The country or state a new state or city belongs to; used only for those two lists. */
  newParent = '';
  /** The existing options of the parent list, offered as suggestions for the parent. */
  parentChoices: string[] = [];
  newDisplayOrder = CONFIG_DEFAULT_DISPLAY_ORDER;
  creating = false;

  constructor(
    private readonly api: ApiService,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {
    translationChanges(this.translate)
      .pipe(takeUntilDestroyed())
      .subscribe(() => (this.columns = this.buildColumns()));
  }

  ngOnInit(): void {
    this.load();
  }

  private buildColumns() {
    return buildConfigOptionsColumns((key) => this.translate.instant(key), this.activeCategory);
  }

  /** The list this one sits under (states under countries, cities under states), or null when it has no hierarchy. */
  get parentCategory(): ConfigCategory | null {
    return CONFIG_PARENT_CATEGORY[this.activeCategory] ?? null;
  }

  get parentPlaceholderKey(): string {
    return CONFIG_I18N.parentPlaceholderPrefix + this.activeCategory;
  }

  private loadParentChoices(): void {
    const parent = this.parentCategory;
    this.parentChoices = [];
    if (!parent) return;
    this.api
      .get<Page<PlatformConfigOption>>('/ops/config/options', { category: parent, size: CONFIG_PARENT_PAGE_SIZE })
      .subscribe({
        next: (result) => (this.parentChoices = result.content.map((option) => option.value)),
        error: () => (this.parentChoices = []),
      });
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  changeSize(size: number): void {
    this.size = size;
    this.page = 0;
    this.load();
  }

  setCategory(category: ConfigCategory): void {
    if (this.activeCategory === category) return;
    this.activeCategory = category;
    this.page = 0;
    this.newParent = '';
    this.columns = this.buildColumns();
    this.loadParentChoices();
    this.load();
  }

  load(): void {
    this.loading = true;
    this.loadFailed = false;
    this.api
      .get<Page<PlatformConfigOption>>('/ops/config/options', {
        category: this.activeCategory,
        page: this.page,
        size: this.size,
      })
      .subscribe({
        next: (result) => {
          this.options = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
        },
        error: () => {
          this.loadFailed = true;
          this.loading = false;
        },
      });
  }

  /** Whether the actions column is shown at all (any one of activate / deactivate). */
  get canToggle(): boolean {
    return this.access.can([PLATFORM_CONFIG_PRIVILEGES.activate, PLATFORM_CONFIG_PRIVILEGES.deactivate]);
  }

  create(): void {
    if (!this.access.can(PLATFORM_CONFIG_PRIVILEGES.create)) return;
    const value = this.newValue.trim();
    if (!value) return;
    const parentValue = this.newParent.trim();
    if (this.parentCategory && !parentValue) {
      this.toast.error(this.translate.instant(CONFIG_I18N.parentRequired));
      return;
    }
    this.creating = true;
    this.api
      .post('/ops/config/options', {
        category: this.activeCategory,
        value,
        ...(this.parentCategory ? { parentValue } : {}),
        displayOrder: this.newDisplayOrder || CONFIG_DEFAULT_DISPLAY_ORDER,
      })
      .subscribe({
        next: () => {
          this.creating = false;
          this.newValue = '';
          this.newParent = '';
          this.newDisplayOrder = CONFIG_DEFAULT_DISPLAY_ORDER;
          this.toast.success(this.translate.instant(CONFIG_I18N.added));
          this.load();
        },
        error: () => {
          this.creating = false;
          this.toast.error(this.translate.instant(CONFIG_I18N.addFailed));
        },
      });
  }

  toggle(option: PlatformConfigOption): void {
    const action = option.active ? 'deactivate' : 'activate';
    if (!this.access.can(PLATFORM_CONFIG_PRIVILEGES[action])) return;
    const i18n = option.active
      ? { title: CONFIG_I18N.deactivateTitle, message: CONFIG_I18N.deactivateMessage, confirm: CONFIG_I18N.deactivateConfirm }
      : { title: CONFIG_I18N.activateTitle, message: CONFIG_I18N.activateMessage, confirm: CONFIG_I18N.activateConfirm };
    this.appDialog
      .confirm({
        icon: option.active ? 'bi-eye-slash' : 'bi-eye',
        title: this.translate.instant(i18n.title, { value: option.value }),
        message: this.translate.instant(i18n.message),
        confirmLabel: this.translate.instant(i18n.confirm),
        destructive: option.active,
      })
      .subscribe((confirmed) => {
        if (confirmed === null) return;
        this.togglingId = option.id;
        this.api.post(`/ops/config/options/${option.id}/${action}`).subscribe({
          next: () => {
            this.togglingId = null;
            this.load();
          },
          error: () => {
            this.togglingId = null;
            this.toast.error(this.translate.instant(CONFIG_I18N.updateFailed));
          },
        });
      });
  }
}
