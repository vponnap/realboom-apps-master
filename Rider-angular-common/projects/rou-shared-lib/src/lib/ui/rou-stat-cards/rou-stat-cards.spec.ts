import { TestBed } from '@angular/core/testing';
import { RouSharedLibModule } from '../../rou-shared-lib.module';
import { RouStatCardItem, RouStatCards } from './rou-stat-cards';

describe('RouStatCards', () => {
  beforeEach(() => TestBed.configureTestingModule({ imports: [RouSharedLibModule] }));

  function render(stats?: RouStatCardItem[]): HTMLElement {
    const fixture = TestBed.createComponent(RouStatCards);
    if (stats) fixture.componentRef.setInput('stats', stats);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('renders nothing when there are no stats', () => {
    expect(render().querySelector('.stat-cards')).toBeNull();
    expect(render([]).querySelector('.stat-cards')).toBeNull();
  });

  it('renders one card per stat with label, value, tone and icon', () => {
    const el = render([
      { label: 'Total', value: 134, icon: 'bi-people-fill', tone: 'blue' },
      { label: 'Active', value: '12', icon: 'bi-check', tone: 'green' },
    ]);
    const cards = el.querySelectorAll('.stat-card');
    expect(cards.length).toBe(2);
    expect(cards[0].querySelector('.stat-label')?.textContent).toBe('Total');
    expect(cards[0].querySelector('.stat-value')?.textContent).toBe('134');
    expect(cards[0].querySelector('.stat-icon')?.classList).toContain('stat-icon--blue');
    expect(cards[0].querySelector('.stat-icon i')?.classList).toContain('bi-people-fill');
    expect(cards[1].querySelector('.stat-icon')?.classList).toContain('stat-icon--green');
    expect(cards[1].querySelector('.stat-value')?.textContent).toBe('12');
  });
});
