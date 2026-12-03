import { Directive, ElementRef, HostListener, inject } from '@angular/core';
import { padAmountText, sanitizeAmountText } from '../utils/money.util';

/**
 * `<input walletAmountInput ...>`: lets only a valid amount be typed or pasted (digits, one decimal point, two decimals) and
 * shows it with two decimals when the person leaves the field ("500.5" becomes "500.50"). The form control is told after every
 * change, so reactive and template forms see the cleaned value.
 */
@Directive({ selector: 'input[walletAmountInput]', standalone: false })
export class WalletAmountInputDirective {
  private readonly input = inject<ElementRef<HTMLInputElement>>(ElementRef).nativeElement;

  @HostListener('input')
  onInput(): void {
    this.set(sanitizeAmountText(this.input.value));
  }

  @HostListener('blur')
  onBlur(): void {
    this.set(padAmountText(sanitizeAmountText(this.input.value)));
  }

  private set(value: string): void {
    if (value === this.input.value) return;
    this.input.value = value;
    this.input.dispatchEvent(new Event('input', { bubbles: true }));
  }
}
