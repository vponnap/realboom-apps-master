// import { Component, Input, Output, EventEmitter, OnInit } from '@angular/core';
// import { AuthService } from '../../shared/services/auth-service';
// import { ApiService } from '../../shared/services/api-service';

// interface NavItem {
//   path: string;
//   icon: string;
//   label: string;
//   section: 'Operations' | 'Management' | 'Insights' | 'System';
//   permission: string | null;
// }

// @Component({
//   selector: 'app-sidebar',
//   templateUrl: './sidebar.html',
//   standalone: false,
//   styleUrl: './sidebar.scss',
// })
// export class Sidebar implements OnInit {
//   @Input() collapsed = false;
//   @Input() mobileOpen = false;
//   @Output() toggle = new EventEmitter<void>();
//   @Output() closeMobile = new EventEmitter<void>();

//   maintenanceAlertCount = 0;

//   navItems: NavItem[] = [
//     { path: '/dashboard',     icon: 'bi-speedometer2',   label: 'Dashboard',      section: 'Operations', permission: null },
//     { path: '/rides',         icon: 'bi-car-front-fill',  label: 'Rides',          section: 'Operations', permission: null },
//     { path: '/station-queue',  icon: 'bi-sign-stop',       label: 'Station Queues', section: 'Operations', permission: null },
//     { path: '/scheduled-cabs', icon: 'bi-calendar-event', label: 'Scheduled Cabs', section: 'Operations', permission: null },
//     { path: '/fleet',         icon: 'bi-truck',           label: 'Fleet',          section: 'Operations', permission: null },
//     { path: '/fare-engine',   icon: 'bi-lightning',       label: 'Fare Engine',    section: 'Operations', permission: 'manage_fares' },
//     { path: '/drivers',       icon: 'bi-car-front',       label: 'Drivers',        section: 'Management', permission: 'approve_drivers' },
//     { path: '/vendors',       icon: 'bi-building',        label: 'Vendors',        section: 'Management', permission: 'approve_vendors' },
//     { path: '/onboarding-types',   icon: 'bi-diagram-3',        label: 'Onboarding Types',   section: 'Management', permission: 'manage_onboarding' },
//     { path: '/onboarding-reviews', icon: 'bi-clipboard-check',  label: 'Onboarding Reviews', section: 'Management', permission: 'manage_onboarding' },
//     { path: '/admin-users',   icon: 'bi-people',          label: 'Admin Users',    section: 'Management', permission: 'manage_roles' },
//     { path: '/support',       icon: 'bi-headset',         label: 'Support',        section: 'Management', permission: 'resolve_disputes' },
//     { path: '/finance',       icon: 'bi-credit-card',     label: 'Finance',        section: 'Insights',   permission: 'view_financials' },
//     { path: '/analytics',     icon: 'bi-bar-chart-line',  label: 'Analytics',      section: 'Insights',   permission: 'export_reports' },
//     { path: '/notifications', icon: 'bi-bell',            label: 'Notifications',  section: 'System',     permission: 'send_notifications' },
//     { path: '/audit',         icon: 'bi-shield-exclamation', label: 'Audit Logs',  section: 'System',     permission: 'audit_logs' },
//     { path: '/settings',      icon: 'bi-gear',            label: 'Settings',       section: 'System',     permission: 'system_config' },
//     { path: '/profile',       icon: 'bi-person-circle',   label: 'My Profile',     section: 'System',     permission: null },
//   ];

//   constructor(public auth: AuthService, private api: ApiService) {}

//   ngOnInit(): void {
//     if (this.auth.isAuthenticated()) {
//       this.api.get<{ alerts: any[] }>('/admin/vehicles/maintenance-alerts', { days: 30 })
//         .subscribe({ next: d => this.maintenanceAlertCount = d.alerts?.length ?? 0, error: () => {} });
//     }
//   }

//   isVisible(item: NavItem): boolean {
//     if (!item.permission || !this.auth.currentUser) return true;
//     return this.auth.canAccess(item.permission);
//   }

//   get visibleNavItems(): NavItem[] {
//     return this.navItems.filter(item => this.isVisible(item));
//   }

//   showSectionLabel(index: number): boolean {
//     if (this.collapsed && !this.mobileOpen) return false;
//     const current = this.visibleNavItems[index];
//     const previous = this.visibleNavItems[index - 1];
//     return !!current && current.section !== previous?.section;
//   }

//   get userInitial(): string {
//     const name = this.auth.currentUser?.name;
//     return name ? name[0].toUpperCase() : (this.auth.currentUser?.role?.[0] ?? 'A').toUpperCase();
//   }

//   get userName(): string {
//     return this.auth.currentUser?.name ?? this.auth.currentUser?.email ?? '';
//   }

//   get userEmail(): string {
//     return this.auth.currentUser?.email ?? '';
//   }

//   get userRole(): string {
//     return (this.auth.currentUser?.role ?? '').replace(/_/g, ' ');
//   }

//   onToggle(): void {
//     this.toggle.emit();
//   }

//   onCloseMobile(): void {
//     this.closeMobile.emit();
//   }

//   logout(): void {
//     this.auth.logout();
//   }
// }
