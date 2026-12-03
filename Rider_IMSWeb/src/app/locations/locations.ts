import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { finalize } from 'rxjs/operators';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import {
  ChangeLocationStatusRequest, LegalEntity, Location, LocationStatusAction, UpsertLegalEntityRequest,
} from '../shared/models/models';
import { LocationFormDialog, LocationFormDialogData } from './location-form-dialog/location-form-dialog';

interface LocationRow extends Location {
  depth: number;
}

interface StatusActionMeta {
  action: LocationStatusAction;
  label: string;
  icon: string;
  cssClass: string;
}

// Which status-change actions are valid from each current status. RETIRED is terminal -- no
// actions are offered once a location reaches it.
const STATUS_ACTIONS_BY_STATUS: Record<string, StatusActionMeta[]> = {
  ACTIVE: [
    { action: 'BLOCK', label: 'Block', icon: 'bi-slash-circle', cssClass: 'danger' },
    { action: 'PUT_IN_MAINTENANCE', label: 'Put in Maintenance', icon: 'bi-tools', cssClass: '' },
    { action: 'RETIRE', label: 'Retire', icon: 'bi-archive', cssClass: 'danger' },
  ],
  BLOCKED: [
    { action: 'UNBLOCK', label: 'Unblock', icon: 'bi-unlock', cssClass: 'approve' },
    { action: 'RETIRE', label: 'Retire', icon: 'bi-archive', cssClass: 'danger' },
  ],
  MAINTENANCE: [
    { action: 'UNBLOCK', label: 'Return to Active', icon: 'bi-play-circle', cssClass: 'approve' },
    { action: 'RETIRE', label: 'Retire', icon: 'bi-archive', cssClass: 'danger' },
  ],
  RETIRED: [],
};

@Component({
  selector: 'app-locations',
  templateUrl: './locations.html',
  styleUrls: ['./locations.scss'],
  standalone: false,
})
export class Locations implements OnInit {
  sites: Location[] = [];
  sitesLoading = false;
  sitesError = false;

  selectedSiteId: string | null = null;
  selectedParentId: string | null = null;

  locationRows: LocationRow[] = [];
  locationsLoading = false;
  locationsError = false;

  legalEntities: LegalEntity[] = [];
  legalEntityById = new Map<string, LegalEntity>();
  legalEntitiesLoading = false;
  legalEntitiesError = false;

  actionLocationId: string | null = null;
  lastUpdated: Date | null = null;

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.fetchSites();
    this.fetchLegalEntities();
  }

  get loading(): boolean {
    return this.sitesLoading || this.locationsLoading;
  }

  get currentParentId(): string | null {
    return this.selectedParentId ?? this.selectedSiteId;
  }

  get currentParentCode(): string {
    return this.getRowCode(this.currentParentId);
  }

  get selectedSite(): Location | null {
    return this.sites.find((s) => s.id === this.selectedSiteId) ?? null;
  }

  fetchSites(): void {
    this.sitesLoading = true;
    this.sitesError = false;
    this.api.get<Location[]>('/v1/sites').pipe(
      finalize(() => {
        this.sitesLoading = false;
        this.cdr.detectChanges();
      }),
    ).subscribe({
      next: (data) => {
        this.sites = data || [];
        this.lastUpdated = new Date();
        if (!this.selectedSiteId && this.sites.length > 0) {
          this.selectSite(this.sites[0].id);
        } else if (this.selectedSiteId && !this.sites.some((s) => s.id === this.selectedSiteId)) {
          this.selectedSiteId = null;
          this.selectedParentId = null;
          this.locationRows = [];
        }
      },
      error: (err) => {
        this.sitesError = true;
        this.sites = [];
        this.notify.error(this.getErrorMessage(err, 'Failed to load sites'));
      },
    });
  }

  selectSite(siteId: string): void {
    if (this.selectedSiteId === siteId) return;
    this.selectedSiteId = siteId;
    this.selectedParentId = null;
    this.fetchLocations();
  }

  fetchLocations(): void {
    if (!this.selectedSiteId) {
      this.locationRows = [];
      return;
    }
    this.locationsLoading = true;
    this.locationsError = false;
    this.api.get<Location[]>('/v1/locations', { siteId: this.selectedSiteId }).pipe(
      finalize(() => {
        this.locationsLoading = false;
        this.cdr.detectChanges();
      }),
    ).subscribe({
      next: (data) => {
        this.locationRows = this.buildHierarchy(data || []);
        this.lastUpdated = new Date();
      },
      error: (err) => {
        this.locationsError = true;
        this.locationRows = [];
        this.notify.error(this.getErrorMessage(err, 'Failed to load locations'));
      },
    });
  }

  toggleParentSelection(row: LocationRow): void {
    this.selectedParentId = this.selectedParentId === row.id ? null : row.id;
  }

  clearParentSelection(): void {
    this.selectedParentId = null;
  }

  getRowCode(id: string | null): string {
    if (!id) return '';
    const row = this.locationRows.find((r) => r.id === id);
    return row?.code ?? this.selectedSite?.code ?? '';
  }

  openCreateSite(): void {
    const ref = this.dialog.open<LocationFormDialog, LocationFormDialogData, boolean>(LocationFormDialog, {
      width: '640px',
      maxWidth: '96vw',
      autoFocus: false,
      panelClass: 'location-form-dialog-panel',
      data: { mode: 'site' },
    });
    ref.afterClosed().subscribe((created) => {
      if (created) {
        this.fetchSites();
      }
    });
  }

  openCreateLocation(): void {
    const siteId = this.selectedSiteId;
    if (!siteId) return;
    const ref = this.dialog.open<LocationFormDialog, LocationFormDialogData, boolean>(LocationFormDialog, {
      width: '640px',
      maxWidth: '96vw',
      autoFocus: false,
      panelClass: 'location-form-dialog-panel',
      data: { mode: 'location', parentId: this.currentParentId ?? siteId, siteId },
    });
    ref.afterClosed().subscribe((created) => {
      if (created) {
        this.fetchLocations();
      }
    });
  }

  availableActions(row: LocationRow): StatusActionMeta[] {
    return STATUS_ACTIONS_BY_STATUS[row.status] ?? [];
  }

  changeStatus(row: LocationRow, meta: StatusActionMeta): void {
    this.appDialog.form({
      title: `${meta.label} — ${row.code}`,
      message: `Provide a reason for changing "${row.name}" to this status. It is recorded on the location's audit trail.`,
      icon: meta.icon,
      confirmText: meta.label,
      variant: meta.cssClass === 'danger' ? 'danger' : 'primary',
      fields: [
        { key: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'e.g. Scheduled rack inspection' },
      ],
    }).subscribe((result) => {
      if (!result) return;
      this.actionLocationId = row.id;
      const payload: ChangeLocationStatusRequest = { action: meta.action, reason: result['reason'] };
      this.api.post<Location>(`/v1/locations/${row.id}/status`, payload).pipe(
        finalize(() => {
          this.actionLocationId = null;
          this.cdr.detectChanges();
        }),
      ).subscribe({
        next: () => {
          this.notify.success(`${row.code} updated`);
          this.fetchLocations();
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, `Failed to update ${row.code}`)),
      });
    });
  }

  fetchLegalEntities(): void {
    this.legalEntitiesLoading = true;
    this.legalEntitiesError = false;
    this.api.get<LegalEntity[]>('/v1/legal-entities').pipe(
      finalize(() => {
        this.legalEntitiesLoading = false;
        this.cdr.detectChanges();
      }),
    ).subscribe({
      next: (data) => {
        this.legalEntities = data || [];
        this.legalEntityById = new Map(this.legalEntities.map((e) => [e.id, e]));
      },
      error: (err) => {
        this.legalEntitiesError = true;
        this.legalEntities = [];
        this.notify.error(this.getErrorMessage(err, 'Failed to load legal entities'));
      },
    });
  }

  createLegalEntity(): void {
    this.appDialog.form({
      title: 'New Legal Entity',
      message: 'Legal entities are required before a site can be created.',
      icon: 'bi-bank',
      confirmText: 'Create',
      fields: [
        { key: 'code', label: 'Code', type: 'text', required: true, placeholder: 'e.g. RC-IN' },
        { key: 'name', label: 'Name', type: 'text', required: true, placeholder: 'e.g. RailCab India Pvt Ltd' },
        { key: 'functionalCurrency', label: 'Functional Currency', type: 'text', required: true, placeholder: 'INR' },
        {
          key: 'allowNegativeStock', label: 'Allow Negative Stock', type: 'text', required: false,
          placeholder: 'true or false',
          helperText: 'Enter "true" to allow negative stock balances, otherwise leave blank for "false".',
        },
      ],
    }).subscribe((result) => {
      if (!result) return;
      const payload: UpsertLegalEntityRequest = {
        code: result['code'].trim().toUpperCase(),
        name: result['name'].trim(),
        functionalCurrency: result['functionalCurrency'].trim().toUpperCase(),
        allowNegativeStock: ['true', 'yes', 'y', '1'].includes((result['allowNegativeStock'] || '').trim().toLowerCase()),
      };
      this.api.post<LegalEntity>('/v1/legal-entities', payload).subscribe({
        next: () => {
          this.notify.success('Legal entity created');
          this.fetchLegalEntities();
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to create legal entity')),
      });
    });
  }

  getStatusClass(status: string): string {
    const map: Record<string, string> = {
      ACTIVE: 'status-pill status-active',
      BLOCKED: 'status-pill status-blocked',
      MAINTENANCE: 'status-pill status-pending',
      RETIRED: 'status-pill status-archived',
    };
    return map[status] || 'status-pill status-unknown';
  }

  formatEnum(value: string | null | undefined): string {
    return value ? value.replace(/_/g, ' ') : '—';
  }

  getLegalEntityLabel(id: string | null): string {
    if (!id) return 'N/A';
    return this.legalEntityById.get(id)?.code ?? this.getIdShort(id);
  }

  getIdShort(id: string): string {
    return id.split('-')[0];
  }

  // Locations come back as a flat list from GET /v1/locations?siteId= -- the hierarchy (up to 6
  // levels deep) must be reconstructed client-side from each row's parentId. This is computed
  // once per fetch (not per row on every change-detection pass): a Map<parentId, Location[]> is
  // built once, depths are memoized in depthCache as each node is first visited, and the result is
  // a single DFS-ordered array carrying its own `depth` so the template only ever reads a plain
  // number per row.
  private buildHierarchy(locations: Location[]): LocationRow[] {
    const byId = new Map<string, Location>();
    locations.forEach((loc) => byId.set(loc.id, loc));

    const depthCache = new Map<string, number>();
    const depthOf = (id: string): number => {
      if (depthCache.has(id)) return depthCache.get(id)!;
      const loc = byId.get(id);
      const parentId = loc?.parentId;
      const depth = parentId && byId.has(parentId) ? depthOf(parentId) + 1 : 0;
      depthCache.set(id, depth);
      return depth;
    };

    const childrenByParent = new Map<string, Location[]>();
    const roots: Location[] = [];
    locations.forEach((loc) => {
      if (loc.parentId && byId.has(loc.parentId)) {
        const siblings = childrenByParent.get(loc.parentId) ?? [];
        siblings.push(loc);
        childrenByParent.set(loc.parentId, siblings);
      } else {
        // Either the true site root (parentId === null) or a node whose parent (the site root)
        // was not included in this flat list -- both belong at the top of the tree.
        roots.push(loc);
      }
    });

    const bySequence = (a: Location, b: Location): number =>
      (a.pickSequence ?? Number.MAX_SAFE_INTEGER) - (b.pickSequence ?? Number.MAX_SAFE_INTEGER)
      || a.code.localeCompare(b.code);

    const rows: LocationRow[] = [];
    const visit = (loc: Location): void => {
      rows.push({ ...loc, depth: depthOf(loc.id) });
      (childrenByParent.get(loc.id) ?? []).sort(bySequence).forEach(visit);
    };
    roots.sort(bySequence).forEach(visit);

    return rows;
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
