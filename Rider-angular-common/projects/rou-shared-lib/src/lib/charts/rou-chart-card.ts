import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

/**
 * The frame every dashboard chart sits in: a rounded card with a title, a small subtitle and a slot on the right for a filter or a
 * "View all" link. The chart (or any content) goes inside. Words are inputs: the library has no translation dependency.
 *
 * Usage: `<rou-chart-card title="Fleet status"><a actions href="/fleet">View fleet</a><rou-chart [spec]="spec"></rou-chart></rou-chart-card>`
 */
@Component({
  selector: 'rou-chart-card',
  standalone: true,
  template: `
    <section class="card">
      <header class="card__head">
        <div>
          <h3 class="card__title">{{ title }}</h3>
          @if (subtitle) {
            <p class="card__subtitle">{{ subtitle }}</p>
          }
        </div>
        <div class="card__actions"><ng-content select="[actions]"></ng-content></div>
      </header>
      <div class="card__body"><ng-content></ng-content></div>
    </section>
  `,
  styles: [`
    :host { display: block; }
    .card { height: 100%; padding: 1rem 1.15rem 1.1rem; background: var(--workspace-panel, #fff); border: 1px solid var(--workspace-border, rgba(0,0,0,.08));
      border-radius: 16px; box-shadow: var(--theme-soft-shadow, 0 6px 24px rgba(0,0,0,.05)); }
    .card__head { display: flex; align-items: flex-start; justify-content: space-between; gap: .75rem; margin-bottom: .6rem; }
    .card__title { margin: 0; font-size: 1rem; font-weight: 700; color: var(--edu-ink, #1b2a4a); }
    .card__subtitle { margin: .15rem 0 0; font-size: .78rem; color: var(--edu-muted, #5a6a7e); }
    .card__actions { font-size: .8rem; font-weight: 600; white-space: nowrap; }
    .card__actions ::ng-deep a { color: var(--rou-link, var(--rou-primary, #0B6E4F)); text-decoration: none; }
    .card__actions ::ng-deep a:hover { text-decoration: underline; }
  `],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RouChartCard {
  @Input({ required: true }) title = '';
  @Input() subtitle = '';
}
