import { TestBed } from '@angular/core/testing';
import { RouterModule } from '@angular/router';
import { App } from './app';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [RouterModule.forRoot([])],
      declarations: [App],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('hosts the routed screens', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('router-outlet')).not.toBeNull();
  });

  it('applies the look remembered in this browser as soon as the app opens', () => {
    localStorage.setItem('rou_appearance', JSON.stringify({ fontScale: 'large', compact: true }));
    document.documentElement.removeAttribute('data-font-scale');
    document.documentElement.removeAttribute('data-compact');

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ imports: [RouterModule.forRoot([])], declarations: [App] });
    TestBed.createComponent(App);

    expect(document.documentElement.getAttribute('data-font-scale')).toBe('large');
    expect(document.documentElement.getAttribute('data-compact')).toBe('true');
    localStorage.removeItem('rou_appearance');
  });
});
