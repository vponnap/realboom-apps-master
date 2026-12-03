import { Component, DestroyRef, ElementRef, EventEmitter, Input, OnInit, Output, ViewChild, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { filter } from 'rxjs/operators';
import { User } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { EngagementPolicyService } from '../../core/services/engagement-policy.service';
import { BrandingService } from '../../core/services/branding.service';
import { NAV_SECTIONS, NavItem, NavSection } from '../nav-items.constants';
import { findNavItemForUrl, visibleNavItems } from '../nav-items.utils';
import { SHELL_I18N } from '../shell.constants';
import { TextSegment, highlightSegments, matchesTokens, searchTokens } from './sidebar-filter.helpers';
import { SIDEBAR_FOCUSABLE_SELECTOR, SIDEBAR_PINNED_MAX, SIDEBAR_RECENTS_SHOWN, SIDEBAR_SEARCH_INDEX } from './sidebar-state.constants';
import { isFocusKey, nextFocusIndex } from './sidebar-state.helpers';
import { SidebarStateService } from './sidebar-state.service';

/** One line of the menu as drawn: the link plus its label split into matched and unmatched pieces. */
export interface NavRow {
  item: NavItem;
  segments: TextSegment[];
}

/** A section with the lines of it that are listed (all of them, or the ones a search leaves). */
export interface NavGroup {
  section: NavSection;
  rows: NavRow[];
}

/**
 * The shell's menu: the member's sections of {@link NAV_SECTIONS}, with the same helpers as the staff portal's sidebar: a search
 * box that narrows the pages, sections that fold (remembered per member), pinned pages and recently opened pages in their own
 * lists, arrow-key navigation, and a compact link to the member's profile at the bottom (the header already offers sign-out).
 * Every link is open to a signed-in member.
 */
@Component({
  selector: 'app-sidebar',
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.scss',
  standalone: false,
})
export class Sidebar implements OnInit {
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly auth = inject(AuthService);
  private readonly state = inject(SidebarStateService);
  private readonly engagement = inject(EngagementPolicyService);

  readonly branding = inject(BrandingService).branding;
  readonly i18n = SHELL_I18N;
  readonly pinnedMax = SIDEBAR_PINNED_MAX;

  @Input() collapsed = false;
  @Input() mobileOpen = false;
  @Output() readonly toggleCollapse = new EventEmitter<void>();
  @Output() readonly closeMobile = new EventEmitter<void>();

  @ViewChild('searchBox') private searchBox?: ElementRef<HTMLInputElement>;

  readonly sections: readonly NavSection[] = NAV_SECTIONS;
  readonly user$: Observable<User | null> = this.auth.user$;

  /** What the member typed in the search box; searching never changes which sections are folded. */
  searchQuery = '';

  /** Path of the menu link the current page belongs to (a page inside a screen keeps its link lit). */
  activePath: string | undefined = findNavItemForUrl(this.router.url)?.path;

  private groupsCache: { key: string; groups: NavGroup[] } = { key: '', groups: [] };
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  ngOnInit(): void {
    this.engagement.ensureLoaded();
    this.auth.user$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((user) => this.state.use(user?.id));
    this.followActivePage();
    this.router.events
      .pipe(
        filter((event): event is NavigationEnd => event instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((event) => {
        this.activePath = findNavItemForUrl(event.urlAfterRedirects)?.path;
        this.followActivePage();
      });
  }

  /** True when only icons are shown (collapsed on a wide screen; the mobile drawer always shows labels). */
  get rail(): boolean {
    return this.collapsed && !this.mobileOpen;
  }

  /** True while a search is applied; the icon-only rail has no search box, so it never filters. */
  get searching(): boolean {
    return !this.rail && searchTokens(this.searchQuery).length > 0;
  }

  /**
   * The sections and lines drawn in the menu, narrowed to the search when one is typed (by the translated label or section, so it
   * works in every language). Rebuilt only when the search or the language changes: the template reads it on every pass.
   */
  get groups(): NavGroup[] {
    const tokens = this.rail ? [] : searchTokens(this.searchQuery);
    const policy = this.engagement.policy();
    const key = `${tokens.join(' ')}|${this.translate.currentLang}|${policy.mode}|${policy.chatAllowed}|${policy.contactDisclosureAllowed}`;
    if (key === this.groupsCache.key) return this.groupsCache.groups;
    const groups: NavGroup[] = [];
    for (const section of this.sections) {
      const sectionLabel = this.translate.instant(section.labelKey) as string;
      const rows: NavRow[] = [];
      for (const item of visibleNavItems(section.items, policy)) {
        const label = this.translate.instant(item.labelKey) as string;
        if (tokens.length === 0) {
          rows.push({ item, segments: [{ text: label, match: false }] });
        } else if (matchesTokens(label, sectionLabel, tokens)) {
          rows.push({ item, segments: highlightSegments(label, tokens) });
        }
      }
      if (rows.length > 0) groups.push({ section, rows });
    }
    this.groupsCache = { key, groups };
    return groups;
  }

  /** How many pages the search found. */
  get resultCount(): number {
    return this.groups.reduce((total, group) => total + group.rows.length, 0);
  }

  /** The pinned pages, in the order they were pinned. */
  get pinnedItems(): NavItem[] {
    return this.itemsOf(this.state.pinnedPaths);
  }

  /** The recently opened pages, newest first, without the pinned ones or the page being viewed. */
  get recentItems(): NavItem[] {
    const skip = new Set<string>([...this.state.pinnedPaths, ...(this.activePath ? [this.activePath] : [])]);
    return this.itemsOf(this.state.recentPaths.filter((path) => !skip.has(path))).slice(0, SIDEBAR_RECENTS_SHOWN);
  }

  get pinnedFull(): boolean {
    return this.state.pinnedFull;
  }

  isPinned(path: string): boolean {
    return this.state.isPinned(path);
  }

  /** The pin is a button beside the link, so a click on it never opens the page. */
  togglePinned(path: string, event: Event): void {
    event.preventDefault();
    event.stopPropagation();
    this.state.togglePinned(path);
  }

  /** Whether a section's lines are listed: a search shows every match and the rail lists everything. */
  isSectionOpen(sectionId: string): boolean {
    return this.searching || this.rail || !this.state.isFolded(sectionId);
  }

  toggleSection(sectionId: string): void {
    this.state.toggleSection(sectionId);
  }

  clearSearch(): void {
    this.searchQuery = '';
  }

  onSearchInput(value: string): void {
    this.searchQuery = value;
  }

  /** Enter opens the first match, the down arrow moves into the menu, Escape clears the search. */
  onSearchKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      this.clearSearch();
      event.preventDefault();
    } else if (event.key === 'ArrowDown') {
      this.focusables()[0]?.focus();
      event.preventDefault();
    } else if (event.key === 'Enter') {
      const first = this.groups[0]?.rows[0]?.item;
      if (first) {
        void this.router.navigateByUrl(first.path);
        this.clearSearch();
        this.closeMobile.emit();
      }
      event.preventDefault();
    }
  }

  /** Up, down, Home and End move between the menu's lines; up from the first line goes back to the search box. */
  onMenuKeydown(event: KeyboardEvent): void {
    if (!isFocusKey(event.key) || event.target === this.searchBox?.nativeElement) return;
    const lines = this.focusables();
    const current = lines.findIndex((el) => el === event.target || el.contains(event.target as Node));
    if (current < 0) return;
    const next = nextFocusIndex(current, lines.length, event.key);
    event.preventDefault();
    if (next === SIDEBAR_SEARCH_INDEX) {
      this.searchBox?.nativeElement.focus();
    } else {
      lines[next]?.focus();
    }
  }

  /** A link was followed: the drawer closes and the search starts over. */
  onNavigate(): void {
    this.clearSearch();
    this.closeMobile.emit();
  }

  displayName(user: User | null): string {
    return user?.name || user?.email || '';
  }

  initial(user: User | null): string {
    return this.displayName(user).charAt(0).toUpperCase();
  }

  trackSection(_: number, group: NavGroup | NavSection): string {
    return 'section' in group ? group.section.id : group.id;
  }

  trackItem(_: number, item: NavItem | NavRow): string {
    return 'item' in item ? item.item.path : item.path;
  }

  /** Opening a page records it as recent and opens the section it is in, so the lit link is never hidden. */
  private followActivePage(): void {
    const path = this.activePath;
    if (!path) return;
    this.state.recordVisit(path);
    const section = this.sections.find((s) => s.items.some((item) => item.path === path));
    if (section) this.state.unfold(section.id);
  }

  private itemsOf(paths: readonly string[]): NavItem[] {
    const policy = this.engagement.policy();
    const all = new Map(visibleNavItems(this.sections.flatMap((section) => section.items), policy).map((item) => [item.path, item]));
    return paths.map((path) => all.get(path)).filter((item): item is NavItem => !!item);
  }

  private focusables(): HTMLElement[] {
    return Array.from(this.host.nativeElement.querySelectorAll<HTMLElement>(SIDEBAR_FOCUSABLE_SELECTOR));
  }
}
