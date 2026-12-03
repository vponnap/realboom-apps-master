import { ChangeDetectorRef, Component, Inject, LOCALE_ID, OnInit, inject } from '@angular/core';
import { formatNumber } from '@angular/common';
import { FormBuilder, FormGroup } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { RouAmount, RouCommonTableColumn, RouMoneyPipe, RouStatCardItem, rouAmountValue } from 'rou-shared-lib';
import { LOCATION_GEOCODE_URL } from '../shared/constants/service-urls.constants';
import { CARTO_LIGHT_TILE_SOURCE } from '../shared/map/admin-map.constants';
import { AdminMap, AdminMapLayer, MapPoint } from '../shared/map/admin-map.models';
import { AdminMapService } from '../shared/map/admin-map.service';
import { ApiService } from '../shared/services/api-service';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { TranslateService } from '@ngx-translate/core';
import { NotificationService } from '../shared/services/notification-service';
import {
  ANALYTICS_TABS,
  AnalyticsColumnDef,
  AnalyticsStatTile,
  CUSTOMER_TREND_COLUMNS,
  CUSTOMERS_STAT_TILES,
  DRIVER_LEADERBOARD_COLUMNS,
  HEATMAP_DAY_KEYS,
  PLATFORM_SUMMARY_LABEL_KEYS,
  REVENUE_TREND_COLUMNS,
  RIDES_STAT_TILES,
  ZONE_COLOR_COOL,
  ZONE_COLOR_HOT,
  ZONE_COLOR_WARM,
  ZONE_CORE_RADIUS_BASE_PX,
  ZONE_CORE_RADIUS_GROWTH_PX,
  ZONE_DEMAND_COLUMNS,
  ZONE_GEOCODE_SUFFIX,
  ZONE_INTENSITY_HOT_LIMIT,
  ZONE_INTENSITY_WARM_LIMIT,
  ZONE_MAP_CREATE_DELAY_MS,
  ZONE_MAP_DEFAULT_CENTER,
  ZONE_MAP_DEFAULT_ZOOM,
  ZONE_MAP_FIT_MAX_ZOOM,
  ZONE_MAP_FIT_PADDING,
  ZONE_MAP_SINGLE_ZONE_ZOOM,
  ZONE_MID_FILL_BASE,
  ZONE_MID_FILL_GROWTH,
  ZONE_MID_RADIUS_BASE_M,
  ZONE_MID_RADIUS_GROWTH_M,
  ZONE_OUTER_FILL_BASE,
  ZONE_OUTER_FILL_GROWTH,
  ZONE_OUTER_RADIUS_BASE_M,
  ZONE_OUTER_RADIUS_GROWTH_M,
} from './analytics.constants';

/** Money arrives as { code, value } (a legacy bare number is still read during the rollout). */
export interface RevenueSummary {
  gross_revenue: RouAmount | null;
  net_revenue: RouAmount | null;
  platform_commission: RouAmount | null;
  gst_collected: RouAmount | null;
}

export interface RevenueTrend {
  period: string;
  gross_revenue: RouAmount | null;
  net_revenue: RouAmount | null;
}

export interface RevenueData {
  summary: RevenueSummary;
  trend: RevenueTrend[];
}

export interface DailyRide {
  date: string;
  ride_count: number;
}

export interface PeakHour {
  day: number;
  hour: number;
  ride_count: number;
}

export interface RidesData {
  total_rides: number;
  completed: number;
  avg_fare: RouAmount | null;
  cancelled_user_pct: number;
  cancelled_driver_pct: number;
  daily_rides: DailyRide[];
  peak_hours: PeakHour[];
}

export interface DriverRow {
  name: string;
  city: string;
  total_rides: number;
  total_requests: number;
  avg_rating: number;
  feedback_count: number;
  acceptance_rate: number;
}

export interface DriversData {
  data: DriverRow[];
}

export interface VendorRow {
  company_name: string;
  total_vehicles: number;
  active_vehicles: number;
  fleet_utilisation_pct: number;
}

export interface VendorsData {
  data: VendorRow[];
}

export interface ZoneRow {
  zone_name: string;
  ride_count: number;
  intensity: number;
  lat?: number;
  lng?: number;
}

export interface ZonesData {
  data: ZoneRow[];
}

/** The part of a place-search result the zone map reads. */
export interface ZoneGeocodeResult {
  latitude?: number | null;
  longitude?: number | null;
}

export interface CustomersData {
  dau: number;
  mau: number;
  retention_rate: number;
  avg_ltv: RouAmount | null;
  trend?: CustomerTrend[];
}

export interface AnalyticsTab {
  id: string;
  labelKey: string;
  icon: string;
}

export interface PlatformSummaryItem {
  key: string;
  label: string;
  value: unknown;
}

export interface CancelSegment {
  name: string;
  value: number;
  color: string;
}

export interface CustomerTrend {
  period: string;
  returning: number;
  new: number;
}

@Component({
  selector: 'app-analytics',
  standalone: false,
  templateUrl: './analytics.html',
  styleUrls: ['./analytics.scss'],
})
export class Analytics implements OnInit {
  /** Formats amounts in the app's locale and currency (tolerates a legacy bare number). */
  private readonly money = new RouMoneyPipe();
  activeTab = 'revenue';
  isLoading = false;
  exportLoading = false;
  summaryError = false;
  lastUpdated: Date | null = null;
  platformSummary: any | null = null;

  dateForm: FormGroup;

  tabs: AnalyticsTab[] = ANALYTICS_TABS;

  // Revenue
  revenueSummary: RevenueSummary = { gross_revenue: null, net_revenue: null, platform_commission: null, gst_collected: null };
  revenueTrend: RevenueTrend[] = [];
  revenueTrendColumns: RouCommonTableColumn<RevenueTrend>[] = [];
  revenueLoading = false;
  revenueError = false;

  // Rides
  ridesData: RidesData = {
    total_rides: 0, completed: 0, avg_fare: null,
    cancelled_user_pct: 0, cancelled_driver_pct: 0,
    daily_rides: [], peak_hours: [],
  };
  ridesStatCards: RouStatCardItem[] = [];
  ridesLoading = false;
  ridesError = false;

  // Drivers
  driverRows: DriverRow[] = [];
  driverColumns: RouCommonTableColumn<DriverRow>[] = [];
  driversLoading = false;
  driversError = false;

  // Vendors
  vendorRows: VendorRow[] = [];
  vendorsLoading = false;
  vendorsError = false;

  // Zones
  zoneRows: ZoneRow[] = [];
  zoneColumns: RouCommonTableColumn<ZoneRow>[] = [];
  zonesLoading = false;
  zonesError = false;
  geocodingStatus: 'idle' | 'loading' | 'done' = 'idle';

  // Customers
  customersData: CustomersData = { dau: 0, mau: 0, retention_rate: 0, avg_ltv: null };
  customersStatCards: RouStatCardItem[] = [];
  customerTrendColumns: RouCommonTableColumn<CustomerTrend>[] = [];
  customersLoading = false;
  customersError = false;

  customerTrendData: CustomerTrend[] = [
    { period: 'Jan', returning: 4000, new: 2400 },
    { period: 'Feb', returning: 5000, new: 2100 },
    { period: 'Mar', returning: 6500, new: 3200 },
    { period: 'Apr', returning: 8000, new: 2900 },
    { period: 'May', returning: 9500, new: 4500 },
  ];

  // Heatmap (peak hours)
  days = HEATMAP_DAY_KEYS;
  hours = Array.from({ length: 24 }, (_, i) => i);

  // Zone demand map (OpenStreetMap or Google, by profile)
  private readonly maps = inject(AdminMapService);
  private readonly envelope = inject(EnvelopeHttpService);
  private zoneMap: AdminMap | null = null;
  private zoneLayer: AdminMapLayer | null = null;
  /** Bumped whenever the map is torn down, so a map still being created for an earlier visit is released on arrival. */
  private zoneMapGeneration = 0;

  constructor(
    private api: ApiService,
    private notifications: NotificationService,
    private fb: FormBuilder,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    @Inject(LOCALE_ID) private locale: string,
  ) {
    const today = new Date();
    const firstOfMonth = new Date(today.getFullYear(), today.getMonth(), 1);
    this.dateForm = this.fb.group({
      from: [this.formatDate(firstOfMonth)],
      to: [this.formatDate(today)],
    });
  }

  ngOnInit(): void {
    this.buildColumns();
    this.ridesStatCards = this.buildRidesStatCards();
    this.customersStatCards = this.buildCustomersStatCards();
    this.loadSummary();
    this.loadTab('revenue');
  }

  // ── Table columns / stat tiles ───────────────────────────────────────────────

  private buildColumns(): void {
    const none = this.translate.instant('adminShared.fields.none');
    const num = (value: number | undefined | null, digits = '1.0-0') => formatNumber(value ?? 0, this.locale, digits);

    this.revenueTrendColumns = this.mapColumns<RevenueTrend>(REVENUE_TREND_COLUMNS, {
      gross_revenue: (row) => this.money.transform(row.gross_revenue, null, none),
      net_revenue: (row) => this.money.transform(row.net_revenue, null, none),
    });

    this.driverColumns = this.mapColumns<DriverRow>(DRIVER_LEADERBOARD_COLUMNS, {
      rank: (row) => String(this.driverRows.indexOf(row) + 1),
      city: (row) => row.city || none,
      total_rides: (row) => row.total_requests > 0
        ? `${num(row.total_rides)} · ${this.translate.instant('adminAnalytics.drivers.ofRequests', { count: row.total_requests })}`
        : num(row.total_rides),
      avg_rating: (row) => {
        if (!(row.avg_rating > 0)) return none;
        const rating = `${num(row.avg_rating, '1.1-1')} / 5`;
        return row.feedback_count > 0
          ? `${rating} · ${this.translate.instant('adminAnalytics.drivers.reviews', { count: row.feedback_count })}`
          : rating;
      },
      acceptance_rate: (row) => row.total_requests > 0 ? `${num(row.acceptance_rate * 100)}%` : none,
    });

    this.zoneColumns = this.mapColumns<ZoneRow>(ZONE_DEMAND_COLUMNS, {
      ride_count: (row) => num(row.ride_count),
      intensity: (row) => `${num(row.intensity * 100)}%`,
      latLng: (row) => row.lat && row.lng
        ? `${num(row.lat, '1.4-4')}, ${num(row.lng, '1.4-4')}`
        : this.translate.instant('adminAnalytics.zones.resolving'),
    });

    this.customerTrendColumns = this.mapColumns<CustomerTrend>(CUSTOMER_TREND_COLUMNS, {
      returning: (row) => num(row.returning),
      new: (row) => num(row.new),
      total: (row) => num(row.returning + row.new),
    });
  }

  private mapColumns<T extends object>(
    defs: readonly AnalyticsColumnDef[],
    renderers: Partial<Record<string, (row: T) => string>>,
  ): RouCommonTableColumn<T>[] {
    return defs.map((col) => ({ key: col.key, label: this.translate.instant(col.labelKey), render: renderers[col.key] }));
  }

  private buildRidesStatCards(): RouStatCardItem[] {
    const d = this.ridesData;
    const values: Record<(typeof RIDES_STAT_TILES)[number]['id'], string> = {
      total_rides: formatNumber(d.total_rides ?? 0, this.locale),
      completed: formatNumber(d.completed ?? 0, this.locale),
      avg_fare: this.money.transform(rouAmountValue(d.avg_fare) ?? 0, d.avg_fare?.code),
    };
    return this.mapStatTiles(RIDES_STAT_TILES, values);
  }

  private buildCustomersStatCards(): RouStatCardItem[] {
    const d = this.customersData;
    const values: Record<(typeof CUSTOMERS_STAT_TILES)[number]['id'], string> = {
      dau: formatNumber(d.dau ?? 0, this.locale),
      mau: formatNumber(d.mau ?? 0, this.locale),
      retention_rate: `${d.retention_rate ?? 0}%`,
      avg_ltv: this.money.transform(rouAmountValue(d.avg_ltv) ?? 0, d.avg_ltv?.code),
    };
    return this.mapStatTiles(CUSTOMERS_STAT_TILES, values);
  }

  private mapStatTiles<K extends string>(tiles: readonly AnalyticsStatTile<K>[], values: Record<K, string>): RouStatCardItem[] {
    return tiles.map((tile) => ({
      label: this.translate.instant(tile.labelKey),
      value: values[tile.id],
      icon: tile.icon,
      tone: tile.tone,
    }));
  }

  loadSummary(): void {
    this.summaryError = false;
    this.api.get<any>('/admin/analytics/summary').subscribe({
      next: (data) => {
        this.platformSummary = data;
        this.lastUpdated = new Date();
        this.cdr.detectChanges();
      },
      error: () => {
        this.platformSummary = null;
        this.summaryError = true;
      },
    });
  }

  get platformSummaryItems(): PlatformSummaryItem[] {
    if (!this.platformSummary) return [];
    const preferredOrder = [
      'totalRides',
      'completedRides',
      'totalDrivers',
      'activeDrivers',
      'pendingDrivers',
      'totalVehicles',
      'activeVehicles',
      'totalVendors',
      'activeVendors',
    ];

    return Object.entries(this.platformSummary)
      .sort(([a], [b]) => {
        const aIdx = preferredOrder.indexOf(a);
        const bIdx = preferredOrder.indexOf(b);
        if (aIdx === -1 && bIdx === -1) return a.localeCompare(b);
        if (aIdx === -1) return 1;
        if (bIdx === -1) return -1;
        return aIdx - bIdx;
      })
      .map(([key, value]) => ({ key, value, label: this.formatSummaryLabel(key) }));
  }

  private formatSummaryLabel(key: string): string {
    const labelKey = PLATFORM_SUMMARY_LABEL_KEYS[key];
    if (labelKey) return this.translate.instant(labelKey);
    return key
      .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
      .replace(/_/g, ' ')
      .replace(/\b\w/g, (char) => char.toUpperCase());
  }

  setActiveTab(tabId: string): void {
    if (this.activeTab === 'zones' && tabId !== 'zones') {
      this.destroyZoneMap();
    }
    this.activeTab = tabId;
    this.loadTab(tabId);
  }

  private loadTab(tabId: string): void {
    switch (tabId) {
      case 'revenue':   this.loadRevenue();   break;
      case 'rides':     this.loadRides();     break;
      case 'drivers':   this.loadDrivers();   break;
      case 'vendors':   this.loadVendors();   break;
      case 'zones':     this.loadZones();     break;
      case 'customers': this.loadCustomers(); break;
    }
  }

  onDateChange(): void {
    const { from, to } = this.dateForm.value;
    if (from && to && new Date(from) > new Date(to)) {
      this.notifications.error(this.translate.instant('adminAnalytics.messages.dateRangeInvalid'));
      return;
    }
    this.loadTab(this.activeTab);
  }

  refreshActiveTab(): void {
    this.loadSummary();
    this.loadTab(this.activeTab);
  }

  private getDateParams(): Record<string, string> {
    const { from, to } = this.dateForm.value;
    return { from_date: from, to_date: to };
  }

  private formatDate(d: Date): string {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  loadRevenue(): void {
    this.revenueLoading = true;
    this.revenueError = false;
    this.api.get<RevenueData>('/admin/analytics/revenue', this.getDateParams())
      .pipe(finalize(() => this.finishLoading('revenueLoading')))
      .subscribe({
        next: (data) => {
          this.revenueSummary = data.summary || this.revenueSummary;
          this.revenueTrend = data.trend || [];
          this.lastUpdated = new Date();
        },
        error: () => {
          this.revenueError = true;
          this.revenueSummary = { gross_revenue: null, net_revenue: null, platform_commission: null, gst_collected: null };
          this.revenueTrend = [];
          this.notifications.error(this.translate.instant('adminAnalytics.messages.revenueFailed'));
        },
      });
  }

  loadRides(): void {
    this.ridesLoading = true;
    this.ridesError = false;
    this.api.get<RidesData>('/admin/analytics/rides', this.getDateParams())
      .pipe(finalize(() => {
        this.ridesStatCards = this.buildRidesStatCards();
        this.finishLoading('ridesLoading');
      }))
      .subscribe({
        next: (data) => {
          this.ridesData = data || this.ridesData;
          this.lastUpdated = new Date();
        },
        error: () => {
          this.ridesError = true;
          this.ridesData = {
            total_rides: 0, completed: 0, avg_fare: null,
            cancelled_user_pct: 0, cancelled_driver_pct: 0,
            daily_rides: [], peak_hours: [],
          };
          this.notifications.error(this.translate.instant('adminAnalytics.messages.ridesFailed'));
        },
      });
  }

  loadDrivers(): void {
    this.driversLoading = true;
    this.driversError = false;
    this.api.get<DriversData>('/admin/analytics/drivers')
      .pipe(finalize(() => this.finishLoading('driversLoading')))
      .subscribe({
        next: (data) => {
          this.driverRows = data.data || [];
          this.lastUpdated = new Date();
        },
        error: () => {
          this.driversError = true;
          this.driverRows = [];
          this.notifications.error(this.translate.instant('adminAnalytics.messages.driversFailed'));
        },
      });
  }

  loadVendors(): void {
    this.vendorsLoading = true;
    this.vendorsError = false;
    this.api.get<VendorsData>('/admin/analytics/vendors')
      .pipe(finalize(() => this.finishLoading('vendorsLoading')))
      .subscribe({
        next: (data) => {
          this.vendorRows = data.data || [];
          this.lastUpdated = new Date();
        },
        error: () => {
          this.vendorsError = true;
          this.vendorRows = [];
          this.notifications.error(this.translate.instant('adminAnalytics.messages.vendorsFailed'));
        },
      });
  }

  loadZones(): void {
    this.zonesLoading = true;
    this.zonesError = false;
    this.geocodingStatus = 'idle';
    this.api.get<ZonesData>('/admin/analytics/zones')
      .pipe(finalize(() => this.finishLoading('zonesLoading')))
      .subscribe({
        next: (data) => {
          this.zoneRows = data.data || [];
          this.lastUpdated = new Date();
          setTimeout(() => this.initZoneMap(), ZONE_MAP_CREATE_DELAY_MS);
        },
        error: () => {
          this.zonesError = true;
          this.zoneRows = [];
          this.notifications.error(this.translate.instant('adminAnalytics.messages.zonesFailed'));
        },
      });
  }

  loadCustomers(): void {
    this.customersLoading = true;
    this.customersError = false;
    this.api.get<CustomersData>('/admin/analytics/customers')
      .pipe(finalize(() => {
        this.customersStatCards = this.buildCustomersStatCards();
        this.finishLoading('customersLoading');
      }))
      .subscribe({
        next: (data) => {
          this.customersData = data || this.customersData;
          if (data?.trend?.length) this.customerTrendData = data.trend;
          this.lastUpdated = new Date();
        },
        error: () => {
          this.customersError = true;
          this.customersData = { dau: 0, mau: 0, retention_rate: 0, avg_ltv: null };
          this.customerTrendData = [];
          this.notifications.error(this.translate.instant('adminAnalytics.messages.customersFailed'));
        },
      });
  }

  exportCSV(): void {
    if (this.exportLoading) return;
    const { from, to } = this.dateForm.value;
    if (from && to && new Date(from) > new Date(to)) {
      this.notifications.error(this.translate.instant('adminAnalytics.messages.dateRangeInvalid'));
      return;
    }

    this.exportLoading = true;
    this.api.getBlob('/admin/analytics/export', { tab: this.activeTab, from_date: from, to_date: to })
      .pipe(finalize(() => {
        this.exportLoading = false;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: (blob) => {
          const url = window.URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = url;
          link.setAttribute('download', `analytics_${this.activeTab}_${from}.csv`);
          document.body.appendChild(link);
          link.click();
          link.remove();
          window.URL.revokeObjectURL(url);
          this.notifications.success(this.translate.instant('adminAnalytics.messages.exportSuccess'));
        },
        error: () => this.notifications.error(this.translate.instant('adminAnalytics.messages.exportFailed')),
      });
  }

  // ── Zone demand map ──────────────────────────────────────────────────────────

  private initZoneMap(): void {
    const container = document.getElementById('zones-map');
    if (!container) return;

    this.destroyZoneMap();
    const generation = this.zoneMapGeneration;
    void this.maps
      .create(container, { center: ZONE_MAP_DEFAULT_CENTER, zoom: ZONE_MAP_DEFAULT_ZOOM, tiles: CARTO_LIGHT_TILE_SOURCE })
      .then((map) => {
        if (generation !== this.zoneMapGeneration) {
          map.destroy();
          return;
        }
        this.zoneMap = map;
        this.zoneLayer = map.createLayer();
        void this.drawZoneMap();
      });
  }

  private async drawZoneMap(): Promise<void> {
    if (!this.zoneMap || !this.zoneRows.length) return;

    const zonesNeedGeocode = this.zoneRows.filter((z) => !z.lat || !z.lng);
    if (zonesNeedGeocode.length > 0) {
      this.geocodingStatus = 'loading';
      this.cdr.detectChanges();

      for (const zone of zonesNeedGeocode) {
        const coords = await this.geocodeZone(zone.zone_name);
        if (coords) {
          zone.lat = coords.lat;
          zone.lng = coords.lng;
        }
      }

      this.geocodingStatus = 'done';
      this.cdr.detectChanges();
    }

    const resolved = this.zoneRows.filter((z) => z.lat && z.lng);
    const map = this.zoneMap;
    const layer = this.zoneLayer;
    if (!resolved.length || !map || !layer) return;

    layer.clear();
    const points: MapPoint[] = [];

    for (const zone of resolved) {
      const center: MapPoint = [zone.lat!, zone.lng!];
      const inten = zone.intensity;
      const color = inten > ZONE_INTENSITY_HOT_LIMIT ? ZONE_COLOR_HOT : inten > ZONE_INTENSITY_WARM_LIMIT ? ZONE_COLOR_WARM : ZONE_COLOR_COOL;

      // Outer glow ring, then a mid ring, then the core dot with its label.
      layer.addCircle(center, ZONE_OUTER_RADIUS_BASE_M + inten * ZONE_OUTER_RADIUS_GROWTH_M, {
        color,
        fillColor: color,
        fillOpacity: ZONE_OUTER_FILL_BASE + inten * ZONE_OUTER_FILL_GROWTH,
      });
      layer.addCircle(center, ZONE_MID_RADIUS_BASE_M + inten * ZONE_MID_RADIUS_GROWTH_M, {
        color,
        fillColor: color,
        fillOpacity: ZONE_MID_FILL_BASE + inten * ZONE_MID_FILL_GROWTH,
      });
      layer.addMarker(
        center,
        { radius: ZONE_CORE_RADIUS_BASE_PX + Math.round(inten * ZONE_CORE_RADIUS_GROWTH_PX), color: '#fff', weight: 2, fillColor: color, fillOpacity: 0.95 },
        { tooltip: this.translate.instant('adminAnalytics.zones.popup', { name: zone.zone_name, count: zone.ride_count, pct: Math.round(inten * 100) }) },
      );
      points.push(center);
    }

    // A single zone is centred; several are fitted into view (with a zoom limit so the map is not pushed in too far).
    if (points.length === 1) {
      map.setView(points[0], ZONE_MAP_SINGLE_ZONE_ZOOM);
    } else {
      map.fitBounds(points, { padding: ZONE_MAP_FIT_PADDING, maxZoom: ZONE_MAP_FIT_MAX_ZOOM });
    }
    map.resize();
  }

  /** The position of a zone from the backend place search; null when nothing is found or the lookup fails. */
  private async geocodeZone(zoneName: string): Promise<{ lat: number; lng: number } | null> {
    try {
      const results = await firstValueFrom(
        this.envelope.get<ZoneGeocodeResult[]>('workflow', LOCATION_GEOCODE_URL, { query: zoneName + ZONE_GEOCODE_SUFFIX }),
      );
      const hit = results?.find((r) => typeof r.latitude === 'number' && typeof r.longitude === 'number');
      return hit ? { lat: hit.latitude as number, lng: hit.longitude as number } : null;
    } catch {
      return null;
    }
  }

  private destroyZoneMap(): void {
    this.zoneMapGeneration++;
    if (this.zoneMap) {
      this.zoneMap.destroy();
      this.zoneMap = null;
      this.zoneLayer = null;
    }
  }

  // ── Chart helpers ────────────────────────────────────────────────────────────

  get cancelSegments(): CancelSegment[] {
    return [
      { name: this.translate.instant('adminAnalytics.rides.userCancelled'), value: this.ridesData.cancelled_user_pct || 0, color: '#ef4444' },
      { name: this.translate.instant('adminAnalytics.rides.driverCancelled'), value: this.ridesData.cancelled_driver_pct || 0, color: '#f97316' },
    ];
  }

  getCancelArcStyle(index: number): { [key: string]: string } {
    const userPct = this.ridesData.cancelled_user_pct || 0;
    const driverPct = this.ridesData.cancelled_driver_pct || 0;
    const total = userPct + driverPct || 1;
    const circumference = 2 * Math.PI * 40;
    if (index === 0) {
      const dash = circumference * (userPct / total);
      return { 'stroke-dasharray': `${dash.toFixed(2)} ${(circumference - dash).toFixed(2)}`, 'stroke-dashoffset': '0', stroke: '#ef4444' };
    } else {
      const userDash = circumference * (userPct / total);
      const dash = circumference * (driverPct / total);
      return { 'stroke-dasharray': `${dash.toFixed(2)} ${(circumference - dash).toFixed(2)}`, 'stroke-dashoffset': `-${userDash.toFixed(2)}`, stroke: '#f97316' };
    }
  }

  getPeakIntensityClass(dayIndex: number, hour: number): string {
    const pt = this.ridesData.peak_hours?.find(p => p.day === dayIndex && p.hour === hour);
    if (!pt || pt.ride_count === 0) return 'intensity-none';
    if (pt.ride_count < 5) return 'intensity-low';
    if (pt.ride_count < 15) return 'intensity-mid';
    return 'intensity-high';
  }

  getPeakTooltip(dayKey: string, hour: number, dayIndex: number): string {
    const pt = this.ridesData.peak_hours?.find(p => p.day === dayIndex && p.hour === hour);
    return this.translate.instant('adminAnalytics.rides.peakTooltip', {
      day: this.translate.instant('adminAnalytics.days.' + dayKey),
      hour,
      count: pt?.ride_count ?? 0,
    });
  }

  get maxGrossRevenue(): number {
    return Math.max(...this.revenueTrend.map(t => rouAmountValue(t.gross_revenue) ?? 0), 1);
  }

  getRevenueBarHeight(amount: RouAmount | null): number {
    return Math.round(((rouAmountValue(amount) ?? 0) / this.maxGrossRevenue) * 100);
  }

  get maxDailyRides(): number {
    return Math.max(...(this.ridesData.daily_rides || []).map(d => d.ride_count || 0), 1);
  }

  getDailyRideBarHeight(count: number): number {
    return Math.round((count / this.maxDailyRides) * 100);
  }

  get maxCustomerValue(): number {
    return Math.max(...this.customerTrendData.map(d => (d.returning + d.new) || 0), 1);
  }

  getCustomerBarHeight(value: number): number {
    return Math.round((value / this.maxCustomerValue) * 100);
  }

  getVendorInitial(name: string): string {
    return name ? name.charAt(0).toUpperCase() : '?';
  }

  private finishLoading(flag: keyof Pick<this, 'revenueLoading' | 'ridesLoading' | 'driversLoading' | 'vendorsLoading' | 'zonesLoading' | 'customersLoading'>): void {
    (this as any)[flag] = false;
    this.cdr.detectChanges();
  }
}
