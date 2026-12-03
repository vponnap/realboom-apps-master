import { TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { RegisterDone } from './register-done';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

describe('RegisterDone', () => {
  function open(outcome: string | null) {
    const fixture = createComponent(RegisterDone, {
      providers: [{ provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => outcome } } } }],
    });
    refresh(fixture);
    return fixture;
  }

  beforeEach(() => TestBed.resetTestingModule());

  it('points a signed-in member at their profile, and explains the plan is activated by staff after payment', () => {
    const fixture = open('ready');
    expect(fixture.componentInstance.signedIn).toBe(true);
    expect(textOf(host(fixture).querySelector('h2'))).toBe('Welcome aboard!');
    expect(textOf(host(fixture).querySelector('[data-testid="register-next"]'))).toContain('relationship manager or agent will activate your plan');
    expect(host(fixture).querySelector('[data-testid="done-profile"]')?.getAttribute('href')).toBe('/profile/edit');
    expect(host(fixture).querySelector('[data-testid="done-home"]')?.getAttribute('href')).toBe('/home');
    expect(host(fixture).querySelector('[data-testid="done-sign-in"]')).toBeNull();
  });

  it('invites a signed-in member to add their photo, which opens the photos tab of the profile', () => {
    const fixture = open('ready');
    const link = host(fixture).querySelector('[data-testid="done-photo"]');
    expect(textOf(link)).toBe('Add your photo');
    expect(link?.getAttribute('href')).toBe('/profile?tab=photos');
    TestBed.resetTestingModule();
    expect(host(open('review')).querySelector('[data-testid="done-photo"]')).toBeNull();
  });

  it('offers sign-in, and no list of next steps, for every other outcome', () => {
    for (const outcome of ['signIn', 'review', 'checkEmail']) {
      TestBed.resetTestingModule();
      const fixture = open(outcome);
      expect(fixture.componentInstance.signedIn).toBe(false);
      expect(host(fixture).querySelector('[data-testid="register-next"]')).toBeNull();
      expect(host(fixture).querySelector('[data-testid="done-sign-in"]')?.getAttribute('href')).toBe('/login');
      expect(host(fixture).querySelector('[data-testid="register-done"]')?.getAttribute('data-outcome')).toBe(outcome);
    }
  });

  it('uses the plainest outcome when the address names none or an unknown one', () => {
    expect(open(null).componentInstance.outcome).toBe('checkEmail');
    TestBed.resetTestingModule();
    expect(open('hacked').componentInstance.outcome).toBe('checkEmail');
  });
});
