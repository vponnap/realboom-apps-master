import { formatNumber } from '@angular/common';
import { AfterViewInit, ChangeDetectorRef, Component, ElementRef, NgZone, OnDestroy, OnInit, ViewChild, ViewEncapsulation, LOCALE_ID, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';
import { Subject, interval } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { AdminMap, AdminMapLayer, AdminMapMarker, MapPoint } from '../shared/map/admin-map.models';
import { AdminMapService } from '../shared/map/admin-map.service';
import { ApiErrorService } from '../shared/services/api-error.service';
import {
  FLEET_MAP_ACTIVE_WINDOWS,
  FLEET_MAP_COORDINATE_FORMAT,
  FLEET_MAP_DEFAULT_ACTIVE_WINDOW,
  FLEET_MAP_DEFAULT_CENTER,
  FLEET_MAP_DEFAULT_PAGE_SIZE,
  FLEET_MAP_DEFAULT_ZOOM,
  FLEET_MAP_FIT_MAX_ZOOM,
  FLEET_MAP_MARKER_STYLE,
  FLEET_MAP_PAGE_SIZE_OPTIONS,
  FLEET_MAP_POLL_MS,
  FLEET_MAP_STALE_MARKER_STYLE,
  FLEET_MAP_TABLE_COLUMNS,
  fleetMapWindowKey,
} from './fleet-map.constants';
import { LiveDriver } from './fleet-map.models';
import { FleetMapService } from './fleet-map.service';
import { drawableDrivers, isStale, secondsSinceSeen } from './fleet-map.util';

/** First slice of the live fleet map (G15): online drivers from the location service on an OpenStreetMap layer. */
@Component({
  selector: 'app-fleet-map',
  standalone: false,
  encapsulation: ViewEncapsulation.None,
  templateUrl: './fleet-map.html',
  styleUrl: './fleet-map.scss',
})
export class FleetMap implements OnInit, AfterViewInit, OnDestroy {
  private readonly service = inject(FleetMapService);
  private readonly errors = inject(ApiErrorService);
  private readonly maps = inject(AdminMapService);
  private readonly translate = inject(TranslateService);
  private readonly zone = inject(NgZone);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  @ViewChild('mapHost', { static: true }) private mapHost!: ElementRef<HTMLElement>;

  private map: AdminMap | null = null;
  private markers: AdminMapLayer | null = null;
  private markerById = new Map<string, AdminMapMarker>();
  private fitted = false;
  private destroyed = false;

  readonly pageSizeOptions = FLEET_MAP_PAGE_SIZE_OPTIONS;
  readonly windows = FLEET_MAP_ACTIVE_WINDOWS;
  /** Driver-list columns, rebuilt when the language changes (headings are translated). */
  columns: RouCommonTableColumn<LiveDriver>[] = [];

  drivers: LiveDriver[] = [];
  total = 0;
  page = 1;
  pageSize = FLEET_MAP_DEFAULT_PAGE_SIZE;
  activeWithin = FLEET_MAP_DEFAULT_ACTIVE_WINDOW;
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;
  /** Server time of the snapshot on screen, for "seen N seconds ago". */
  snapshotMs = 0;

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.translate.onLangChange.pipe(takeUntil(this.destroy$)).subscribe(() => {
      this.columns = this.buildColumns();
      this.cdr.markForCheck();
    });
    this.load();
    interval(FLEET_MAP_POLL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.load(true));
  }

  ngAfterViewInit(): void {
    // The map library attaches many DOM listeners; keep them outside Angular's change detection.
    void this.zone.runOutsideAngular(() =>
      this.maps
        .create(this.mapHost.nativeElement, {
          center: FLEET_MAP_DEFAULT_CENTER,
          zoom: FLEET_MAP_DEFAULT_ZOOM,
          worldCopyJump: true,
        })
        .then((map) => {
          if (this.destroyed) {
            map.destroy();
            return;
          }
          this.map = map;
          this.markers = map.createLayer();
          this.draw();
        }),
    );
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
    this.markers?.clear();
    this.map?.destroy();
    this.map = null;
    this.markers = null;
    this.markerById.clear();
  }

  load(silent = false): void {
    if (!silent) this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .liveDrivers(this.page - 1, this.pageSize, this.activeWithin)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.drivers = drawableDrivers(view.items);
          this.total = view.total;
          this.snapshotMs = view.generatedAtMs;
          this.lastUpdated = new Date();
          this.draw();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminFleetMap.loadError');
        },
      });
  }

  onFilter(): void {
    this.page = 1;
    this.fitted = false;
    this.load();
  }

  onPage(page: number): void {
    this.page = page;
    this.fitted = false;
    this.load();
  }

  onPageSize(size: number): void {
    this.pageSize = size;
    this.onFilter();
  }

  windowKey(seconds: number): string {
    return fleetMapWindowKey(seconds);
  }

  seenAgo(driver: LiveDriver): number {
    return secondsSinceSeen(driver, this.snapshotMs);
  }

  stale(driver: LiveDriver): boolean {
    return isStale(driver, this.snapshotMs);
  }

  /** Centres the map on a driver chosen from the list and opens its label. */
  focus(driver: LiveDriver): void {
    const marker = this.markerById.get(driver.driverId);
    if (!this.map || !marker) return;
    this.zone.runOutsideAngular(() => {
      this.map?.setView([driver.latitude, driver.longitude], Math.max(this.map.getZoom(), FLEET_MAP_FIT_MAX_ZOOM - 2));
      marker.openTooltip();
    });
  }

  private buildColumns(): RouCommonTableColumn<LiveDriver>[] {
    return FLEET_MAP_TABLE_COLUMNS.map((col) => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: this.cellRenderer(col.key),
    }));
  }

  /** Cells that are not a plain field of the driver: coordinates and the "seen N s ago" text. */
  private cellRenderer(key: string): ((row: LiveDriver) => string) | undefined {
    if (key === 'latitude') {
      return (d) =>
        `${formatNumber(d.latitude, this.locale, FLEET_MAP_COORDINATE_FORMAT)}, ${formatNumber(d.longitude, this.locale, FLEET_MAP_COORDINATE_FORMAT)}`;
    }
    if (key === 'lastSeenMs') {
      return (d) => {
        const seen = this.translate.instant('adminFleetMap.seenAgo', { seconds: this.seenAgo(d) });
        return this.stale(d) ? `${seen} · ${this.translate.instant('adminFleetMap.stale')}` : seen;
      };
    }
    return undefined;
  }

  private draw(): void {
    if (!this.map || !this.markers) return;
    const map = this.map;
    const layer = this.markers;
    this.zone.runOutsideAngular(() => {
      layer.clear();
      this.markerById.clear();
      const points: MapPoint[] = [];
      for (const d of this.drivers) {
        const style = this.stale(d) ? FLEET_MAP_STALE_MARKER_STYLE : FLEET_MAP_MARKER_STYLE;
        const marker = layer.addMarker([d.latitude, d.longitude], { ...style }, { tooltip: this.label(d) });
        this.markerById.set(d.driverId, marker);
        points.push([d.latitude, d.longitude]);
      }
      // Fit once per query; later refreshes must not pull the view away from where the admin panned to.
      if (points.length > 0 && !this.fitted) {
        map.fitBounds(points, { maxZoom: FLEET_MAP_FIT_MAX_ZOOM, padding: 32 });
        this.fitted = true;
      }
    });
    this.cdr.markForCheck();
  }

  /** Tooltip text as a DOM node, so a driver id can never be interpreted as HTML. */
  private label(driver: LiveDriver): HTMLElement {
    const el = document.createElement('span');
    el.textContent = `${driver.driverId} Â· ${this.translate.instant('adminFleetMap.seenAgo', { seconds: this.seenAgo(driver) })}`;
    return el;
  }
}
