import { Component, OnInit } from '@angular/core';
import { Router, NavigationEnd, NavigationStart, NavigationCancel, NavigationError } from '@angular/router';
import { ScreenViewReporter } from '../shared/services/screen-view-reporter.service';

interface Crumb { label: string; path?: string; }

const PAGE_META: Record<string, { title: string; crumbs: Crumb[] }> = {
  '/dashboard':     { title: 'Dashboard',           crumbs: [{ label: 'Dashboard' }] },
  '/admin-users':   { title: 'Admin Users',          crumbs: [{ label: 'Management' }, { label: 'Admin Users' }] },
  '/drivers':       { title: 'Driver Management',    crumbs: [{ label: 'Management' }, { label: 'Drivers' }] },
  '/vendors':       { title: 'Vendor Management',    crumbs: [{ label: 'Management' }, { label: 'Vendors' }] },
  '/rides':         { title: 'Ride Management',      crumbs: [{ label: 'Operations' }, { label: 'Rides' }] },
  '/finance':       { title: 'Finance & Payouts',    crumbs: [{ label: 'Insights' }, { label: 'Finance' }] },
  '/support':       { title: 'Support Center',       crumbs: [{ label: 'Management' }, { label: 'Support' }] },
  '/fare-engine':   { title: 'Fare Engine',          crumbs: [{ label: 'Operations' }, { label: 'Fare Engine' }] },
  '/fleet':         { title: 'Fleet Management',     crumbs: [{ label: 'Operations' }, { label: 'Fleet' }] },
  '/analytics':     { title: 'Analytics & Reports',  crumbs: [{ label: 'Insights' }, { label: 'Analytics' }] },
  '/notifications': { title: 'Notifications',        crumbs: [{ label: 'System' }, { label: 'Notifications' }] },
  '/audit':         { title: 'Audit Logs',           crumbs: [{ label: 'System' }, { label: 'Audit Logs' }] },
  '/audit-events':  { title: 'Audit & Communication Logs', crumbs: [{ label: 'System' }, { label: 'Audit & Communication Logs' }] },
  '/settings':      { title: 'Platform Settings',    crumbs: [{ label: 'System' }, { label: 'Settings' }] },
};

@Component({
  selector: 'app-layout',
  templateUrl: './layout.html',
  standalone: false,
  styleUrl: './layout.scss',
})
export class Layout implements OnInit {
  collapsed = false;
  mobileOpen = false;
  pageTitle = 'BEST RIDE Admin';
  breadcrumbs: Crumb[] = [];
  routeLoading = false;

  constructor(private router: Router, private screenViews: ScreenViewReporter) {}

  ngOnInit(): void {
    // Background screen-view reporting for every signed-in screen (idempotent; fire-and-forget).
    this.screenViews.start();
    this.router.events.subscribe(e => {
      if (e instanceof NavigationStart) {
        this.routeLoading = true;
      } else if (e instanceof NavigationEnd) {
        this.routeLoading = false;
        const path = '/' + e.urlAfterRedirects.split('/').slice(1, 2).join('');
        const meta = PAGE_META[path];
        this.pageTitle = meta?.title ?? 'BEST RIDE Admin';
        this.breadcrumbs = meta?.crumbs ?? [];
        this.mobileOpen = false;
      } else if (e instanceof NavigationCancel || e instanceof NavigationError) {
        this.routeLoading = false;
      }
    });
  }

  toggleSidebar(): void {
    this.collapsed = !this.collapsed;
  }

  openMobile(): void {
    this.mobileOpen = true;
  }

  closeMobile(): void {
    this.mobileOpen = false;
  }
}
