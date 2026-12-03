import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { WalletAmountInputDirective } from './amount-input.directive';

@Component({ selector: 'app-host', standalone: false, template: '<input walletAmountInput />' })
class Host {}

describe('WalletAmountInputDirective', () => {
  function type(input: HTMLInputElement, text: string): void {
    input.value = text;
    input.dispatchEvent(new Event('input', { bubbles: true }));
  }

  it('cleans what is typed and pads to two decimals on leaving the field', async () => {
    await TestBed.configureTestingModule({ declarations: [Host, WalletAmountInputDirective] }).compileComponents();
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const input = fixture.nativeElement.querySelector('input') as HTMLInputElement;
    let last = '';
    input.addEventListener('input', () => (last = input.value));

    type(input, '₹1,500.505');
    expect(input.value).toBe('1500.50');
    type(input, '500.5');
    input.dispatchEvent(new Event('blur'));
    await fixture.whenStable();
    expect(input.value).toBe('500.50');
    expect(last).toBe('500.50');
  });
});
