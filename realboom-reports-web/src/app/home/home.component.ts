import { Component, OnInit, OnDestroy, inject } from '@angular/core';
import { PostService } from '../shared/service/post.service';
import { APIPath } from '../shared/api-enum';
import { animate, query, stagger, style, transition, trigger } from '@angular/animations';
import { TranslateService } from '@ngx-translate/core';
import { RouChartSpec, RouPrivilegeAccessService } from 'rou-shared-lib';
import { LoaderService } from '../shared/service/loader.service';
import { ToastService } from '../shared/service/toast.service';
import { DASHBOARD_FREQUENCY_FILTERS } from '../shared/dashboard-graph/dashboard-graph.constants';
import { REPORTS_PRIVILEGES } from '../core/constants/reports-privileges.constants';
import { HomeKpi, formatShareSpec, homeKpis, outcomeSpec } from './home.helpers';
import { HOME_ACTIVITY_PAGE_SIZE, HOME_DEFAULT_FREQUENCY, HOME_DELIVERY_STATUSES_OK } from './home.constants';

/** The reports dashboard: counters per format, active products, two charts and the recent activity list. */
@Component({
  selector: 'app-home',
  standalone: false,
  templateUrl: './home.component.html',
  styleUrl: './home.component.scss',
  animations: [
    trigger('fadeInCard', [
      transition(':enter', [
        style({ opacity: 0, transform: 'translateY(20px)' }),
        animate('500ms ease-out', style({ opacity: 1, transform: 'translateY(0)' }))
      ])
    ]),
    trigger('listAnimation', [
      transition('* => *', [
        query(':enter', [
          style({ opacity: 0, transform: 'translateY(20px)' }),
          stagger(100, [
            animate('1500ms ease-out', style({ opacity: 1, transform: 'translateY(0)' }))
          ])
        ], { optional: true })
      ])
    ]),
  ]
})
export class HomeComponent implements OnInit, OnDestroy {
  autorefersh!: boolean;
  private readonly translate = inject(TranslateService);
  private readonly privileges = inject(RouPrivilegeAccessService);
  /** The recent-activity list reads the generated-reports search, which has its own privilege. */
  readonly canSeeActivity = this.privileges.can(REPORTS_PRIVILEGES.generatedQuery);
  constructor(private postService: PostService, public loader: LoaderService, private toaster: ToastService) {
  }
  intervalId: any;
  ngOnInit() {
    this.getLiveMetrics(this.filterSelectedforCount);
    this.getActiveProducts(this.filterSelected);
    if (this.canSeeActivity) {
      this.getRecentActivities(this.filterSelectedforActivity);
    }
  }
  totalReportsGeneratedToday!: number;
  totalReportsFailedToday!: number;
  xlsxGeneratedCount!: number;
  xlsxFailedCount!: number;
  csvGeneratedCount!: number;
  csvFailedCount!: number;
  pdfGeneratedCount!: number;
  pdfFailedCount!: number;
  /** What the home draws from the counters; rebuilt once per answer so the charts redraw only on new data. */
  kpis: HomeKpi[] = [];
  formatChart: RouChartSpec | null = null;
  outcomeChart: RouChartSpec | null = null;
  filterSelected: string = HOME_DEFAULT_FREQUENCY;
  filterSelectedforCount: string = HOME_DEFAULT_FREQUENCY;
  filterSelectedforActivity: string = HOME_DEFAULT_FREQUENCY;
  filters = DASHBOARD_FREQUENCY_FILTERS;

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(key, params);
  }
  getLiveMetrics(filterSelected: any) {
    this.loader.show();
    let obj = {
      "frequencyEnum": filterSelected
    }
    this.postService.doPost(APIPath.DASHBOARD_LIVERMETRICS, obj).subscribe((res: any) => {
      if (res.success) {
        let data = res.responseObject;
        this.totalReportsGeneratedToday = data.totalReportsGenerated;
        this.totalReportsFailedToday = data.totalReportsFailed;
        this.xlsxGeneratedCount = data.xlsxGeneratedCount;
        this.xlsxFailedCount = data.xlsxFailedCount;
        this.csvGeneratedCount = data.csvGeneratedCount;
        this.csvFailedCount = data.csvFailedCount;
        this.pdfGeneratedCount = data.pdfGeneratedCount;
        this.pdfFailedCount = data.pdfFailedCount;
        const tr = (key: string, params?: Record<string, unknown>): string => this.t(key, params);
        this.kpis = homeKpis(data, tr);
        this.formatChart = formatShareSpec(data, tr);
        this.outcomeChart = outcomeSpec(data, tr);
        this.toaster.success(this.t('reports.common.toasts.retrieve'), res.message.toString());
      } else {
        this.toaster.error(this.t('reports.common.toasts.apiFailed'), res.message?.toString());
      }
    }, err => {
      this.toaster.error(this.t('reports.common.toasts.apiFailed'), err.errorMessage?.toString());
    })
  }
  getActiveProducts(filterSelected: any) {
    this.loader.show();
    let obj = {
      "frequencyEnum": filterSelected
    }
    this.postService.doPost(APIPath.DASHBOARD_ACTIVE_PRODUCTS, obj).subscribe((res: any) => {
      if (res.success) {
        this.systems = res.responseObject;
        this.toaster.success(this.t('reports.common.toasts.retrieve'), res.message.toString());
      } else {
        this.toaster.error(this.t('reports.common.toasts.apiFailed'), res.message?.toString());
      }
    }, (err: any) => {
      this.toaster.error(this.t('reports.common.toasts.apiFailed'), err.errorMessage?.toString());
    })
  }
  ngOnDestroy(): void {
    if (this.intervalId) {
      clearInterval(this.intervalId); // stop on component destroy
    }
  }
  systems: any[] = [];
  activities: any[] = [];
  getRecentActivities(filterSelectedforActivity: string): void {
    const { startDate, endDate } = this.getDateRange(filterSelectedforActivity);
    this.loader.show();
    const requestBody = {
      page: 0,
      size: 30,
      sortField: 'id',
      sortOrder: 'DESC',
      searchAfter: null,
      requestObject: {
        group: {
          criteria1: 0,
          group: [
            {
              criteria1: 0,
              group: [
                {
                  field: 'fileGeneratedDate',
                  operator: 'LTE',
                  value: endDate
                },
                {
                  field: 'fileGeneratedDate',
                  operator: 'GTE',
                  value: startDate
                }
              ]
            }
          ]
        }
      }
    };
    this.postService.doPostGetAllWithSearch(APIPath.REPORTS_SEARCH, 0, HOME_ACTIVITY_PAGE_SIZE, requestBody).subscribe((res: any) => {
      if (res.responseObject.records && res.success) {
        this.activities = res.responseObject.records;
        this.toaster.success(this.t('reports.common.toasts.retrieve'), res.message.toString());
      } else {
        this.toaster.error(this.t('reports.common.toasts.apiFailed'), res.message?.toString());
      }
    }, err => {
      this.toaster.error(this.t('reports.common.toasts.apiFailed'), err.errorMessage?.toString());
    })
  }

  timeAgo(dateStr: string, timeStr: string) {
    const fullDateTime = new Date(`${dateStr} ${timeStr}`);
    if (isNaN(fullDateTime.getTime())) {
      return this.t('reports.dashboard.timeAgo.invalidDate');
    }
    const now = new Date();
    const diffMs = now.getTime() - fullDateTime.getTime();
    const seconds = Math.floor(diffMs / 1000);
    const minutes = Math.floor(seconds / 60);
    const hours = Math.floor(minutes / 60);
    const days = Math.floor(hours / 24);
    const months = Math.floor(days / 30);
    const years = Math.floor(days / 365);
    if (seconds < 60) return this.t('reports.dashboard.timeAgo.justNow');
    if (minutes < 60) return this.t(minutes > 1 ? 'reports.dashboard.timeAgo.minutesAgo' : 'reports.dashboard.timeAgo.minuteAgo', { count: minutes });
    if (hours < 24) return this.t(hours > 1 ? 'reports.dashboard.timeAgo.hoursAgo' : 'reports.dashboard.timeAgo.hourAgo', { count: hours });
    if (days < 30) return this.t(days > 1 ? 'reports.dashboard.timeAgo.daysAgo' : 'reports.dashboard.timeAgo.dayAgo', { count: days });
    if (months < 12) return this.t(months > 1 ? 'reports.dashboard.timeAgo.monthsAgo' : 'reports.dashboard.timeAgo.monthAgo', { count: months });
    return this.t(years > 1 ? 'reports.dashboard.timeAgo.yearsAgo' : 'reports.dashboard.timeAgo.yearAgo', { count: years });
  }
  /** "Successfully" for a delivered report, "Failed" for every other delivery status (translated). */
  getStatus(itemStatus: string): string {
    const status = itemStatus?.toUpperCase();
    if (HOME_DELIVERY_STATUSES_OK.includes(status)) {
      return this.t('reports.dashboard.activity.successfully');
    }
    return this.t('reports.dashboard.activity.failed');
  }
  getDateRange(frequency: string) {
    const today = new Date();
    const todayStr = today.toISOString().split('T')[0];

    let start: Date;

    switch (frequency) {
      case 'LAST_24_HOURS':
        start = new Date(todayStr);
        break;

      case 'LAST_7_DAYS':
        start = new Date();
        start.setDate(today.getDate() - 7);
        break;

      case 'CURRENT_MONTH':
        start = new Date(today.getFullYear(), today.getMonth(), 1);
        break;

      case 'LAST_30_DAYS':
        start = new Date();
        start.setDate(today.getDate() - 30);
        break;

      case 'CURRENT_YEAR':
        start = new Date(today.getFullYear(), 0, 1);
        break;

      default:
        throw new Error('Invalid frequency');
    }

    return {
      startDate: start.toISOString().split('T')[0],
      endDate: todayStr
    };
  }
}
