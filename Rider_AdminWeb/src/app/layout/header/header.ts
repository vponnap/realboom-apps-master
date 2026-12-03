// import {
//   Component, ElementRef, HostListener, Input, OnDestroy, OnInit, Output, EventEmitter,
// } from '@angular/core';
// import { Router } from '@angular/router';
// import { Subscription } from 'rxjs';
// import { AuthService } from '../../shared/services/auth-service';
// import { InAppNotificationService } from '../../shared/services/in-app-notification-service';
// import { ThemeService } from '../../shared/services/theme-service';
// import { FcmService } from '../../shared/services/fcm-service';
// import { InAppNotification, InAppNotificationType } from '../../shared/models/models';

// interface NavSuggestion { label: string; path: string; icon: string; section: string; }

// @Component({
//   selector: 'app-header',
//   templateUrl: './header.html',
//   standalone: false,
//   styleUrl: './header.scss',
// })
// export class Header implements OnInit, OnDestroy {
//   @Input() title = 'BEST RIDE Admin';
//   @Input() breadcrumbs: Array<{ label: string }> = [];
//   @Output() menuClick = new EventEmitter<void>();

//   dropdownOpen = false;
//   avatarMenuOpen = false;
//   notifications: InAppNotification[] = [];
//   unreadCount = 0;

//   searchQuery = '';
//   searchOpen = false;
//   searchFocusIndex = -1;

//   private readonly allNavItems: NavSuggestion[] = [
//     { label: 'Dashboard',        path: '/dashboard',     icon: 'bi-speedometer2',      section: 'Operations' },
//     { label: 'Rides',            path: '/rides',         icon: 'bi-car-front-fill',      section: 'Operations' },
//     { label: 'Fleet',            path: '/fleet',         icon: 'bi-truck',              section: 'Operations' },
//     { label: 'Fare Engine',      path: '/fare-engine',   icon: 'bi-lightning',          section: 'Operations' },
//     { label: 'Drivers',          path: '/drivers',       icon: 'bi-car-front',          section: 'Management' },
//     { label: 'Vendors',          path: '/vendors',       icon: 'bi-building',           section: 'Management' },
//     { label: 'Admin Users',      path: '/admin-users',   icon: 'bi-people',             section: 'Management' },
//     { label: 'Support',          path: '/support',       icon: 'bi-headset',            section: 'Management' },
//     { label: 'Finance',          path: '/finance',       icon: 'bi-credit-card',        section: 'Insights'   },
//     { label: 'Analytics',        path: '/analytics',     icon: 'bi-bar-chart-line',     section: 'Insights'   },
//     { label: 'Notifications',    path: '/notifications', icon: 'bi-bell',               section: 'System'     },
//     { label: 'Audit Logs',       path: '/audit',         icon: 'bi-shield-exclamation', section: 'System'     },
//     { label: 'Settings',         path: '/settings',      icon: 'bi-gear',               section: 'System'     },
//     { label: 'Change Password',  path: '/auth/change-password', icon: 'bi-key-fill',   section: 'Account'    },
//   ];

//   private subs: Subscription[] = [];

//   constructor(
//     public auth: AuthService,
//     public inAppService: InAppNotificationService,
//     public theme: ThemeService,
//     private router: Router,
//     private elRef: ElementRef,
//     private fcm: FcmService,
//   ) {}

//   ngOnInit(): void {
//     this.subs.push(
//       this.inAppService.notifications$.subscribe(n => (this.notifications = n.slice(0, 8))),
//       this.inAppService.unreadCount$.subscribe(c => (this.unreadCount = c)),
//       // Set up FCM when a user session is active; clean up when they log out.
//       this.auth.user$.subscribe(user => {
//         if (user) {
//           this.fcm.setup();
//         } else {
//           this.fcm.cleanup();
//         }
//       }),
//     );
//   }

//   ngOnDestroy(): void {
//     this.subs.forEach(s => s.unsubscribe());
//   }

//   get userInitial(): string {
//     const name = this.auth.currentUser?.name;
//     return name ? name[0].toUpperCase() : (this.auth.currentUser?.role?.[0] ?? 'A').toUpperCase();
//   }

//   get userName(): string {
//     return this.auth.currentUser?.name ?? '';
//   }

//   get userEmail(): string {
//     return this.auth.currentUser?.email ?? '';
//   }

//   get userRole(): string {
//     return (this.auth.currentUser?.role ?? '').replace(/_/g, ' ');
//   }

//   get searchSuggestions(): NavSuggestion[] {
//     const q = this.searchQuery.trim().toLowerCase();
//     if (!q) return this.allNavItems.slice(0, 6);
//     return this.allNavItems.filter(n =>
//       n.label.toLowerCase().includes(q) || n.section.toLowerCase().includes(q),
//     );
//   }

//   onSearchFocus(): void {
//     this.searchOpen = true;
//     this.searchFocusIndex = -1;
//     if (this.dropdownOpen) this.dropdownOpen = false;
//     if (this.avatarMenuOpen) this.avatarMenuOpen = false;
//   }

//   onSearchBlur(): void {
//     setTimeout(() => { this.searchOpen = false; this.searchFocusIndex = -1; }, 150);
//   }

//   onSearchKeydown(event: KeyboardEvent): void {
//     const items = this.searchSuggestions;
//     if (event.key === 'ArrowDown') {
//       event.preventDefault();
//       this.searchFocusIndex = Math.min(this.searchFocusIndex + 1, items.length - 1);
//     } else if (event.key === 'ArrowUp') {
//       event.preventDefault();
//       this.searchFocusIndex = Math.max(this.searchFocusIndex - 1, -1);
//     } else if (event.key === 'Enter' && this.searchFocusIndex >= 0) {
//       event.preventDefault();
//       this.navigateTo(items[this.searchFocusIndex]);
//     } else if (event.key === 'Escape') {
//       this.searchOpen = false;
//       this.searchQuery = '';
//     }
//   }

//   navigateTo(item: NavSuggestion): void {
//     this.searchOpen = false;
//     this.searchQuery = '';
//     this.router.navigate([item.path]);
//   }

//   toggleAvatarMenu(): void {
//     this.avatarMenuOpen = !this.avatarMenuOpen;
//     if (this.avatarMenuOpen) this.dropdownOpen = false;
//   }

//   closeAvatarMenu(): void {
//     this.avatarMenuOpen = false;
//   }

//   logout(): void {
//     this.avatarMenuOpen = false;
//     this.auth.logout();
//   }

//   get badgeLabel(): string {
//     return this.unreadCount > 99 ? '99+' : String(this.unreadCount);
//   }

//   onMenuClick(): void {
//     this.menuClick.emit();
//   }

//   toggleDropdown(): void {
//     this.dropdownOpen = !this.dropdownOpen;
//   }

//   @HostListener('document:click', ['$event'])
//   onDocumentClick(event: Event): void {
//     if (!this.elRef.nativeElement.contains(event.target)) {
//       this.dropdownOpen = false;
//       this.avatarMenuOpen = false;
//     }
//   }

//   onNotificationClick(n: InAppNotification): void {
//     if (!n.read) {
//       this.inAppService.markAsRead(n.id);
//     }
//     this.dropdownOpen = false;
//     const route = this.resolveRoute(n);
//     if (route) this.router.navigate(route);
//   }

//   private resolveRoute(n: InAppNotification): string[] | null {
//     if (!n.referenceId) return null;
//     const type = n.referenceType?.toUpperCase();
//     if (type === 'DRIVER') return ['/drivers', n.referenceId];
//     if (type === 'VENDOR') return ['/vendors', n.referenceId];
//     if (type === 'TICKET') return ['/support', n.referenceId];
//     return null;
//   }

//   onMarkAllRead(): void {
//     this.inAppService.markAllAsRead();
//   }

//   viewAll(): void {
//     this.dropdownOpen = false;
//     this.router.navigate(['/notifications/in-app']);
//   }

//   notificationIcon(type: InAppNotificationType): string {
//     if (type.startsWith('DRIVER')) return 'bi-person-fill';
//     if (type.startsWith('VENDOR')) return 'bi-shop';
//     if (type.startsWith('SUPPORT')) return 'bi-headset';
//     if (type.startsWith('PAYOUT')) return 'bi-cash-stack';
//     if (type === 'REFUND_REQUESTED') return 'bi-arrow-return-left';
//     return 'bi-bell-fill';
//   }

//   notificationIconColor(type: InAppNotificationType): string {
//     if (type.includes('APPROVED') || type.includes('COMPLETED')) return 'icon-green';
//     if (type.includes('REJECTED') || type.includes('SUSPENDED')) return 'icon-red';
//     if (type.includes('ALERT') || type.includes('REQUESTED')) return 'icon-amber';
//     return 'icon-blue';
//   }

//   timeAgo(isoString: string): string {
//     const diff = Date.now() - new Date(isoString).getTime();
//     const m = Math.floor(diff / 60000);
//     if (m < 1) return 'just now';
//     if (m < 60) return `${m}m ago`;
//     const h = Math.floor(m / 60);
//     if (h < 24) return `${h}h ago`;
//     return `${Math.floor(h / 24)}d ago`;
//   }
// }
