import { Component, Input, OnInit, forwardRef, inject } from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { FranchiseDirectory } from './franchise-directory.service';

/**
 * Picks a franchise by its code (and the applications and places it covers) instead of a pasted id. The form keeps the franchise's
 * id, as it did with the text box; the reader sees the code. Works with {@code formControlName} and {@code [(ngModel)]}. While the list
 * is read it shows a spinner; when it cannot be read (no access, or the service is down) the control becomes a text box for an id with
 * a notice and a retry, so the screen still works.
 */
@Component({
  selector: 'app-franchise-picker',
  standalone: false,
  templateUrl: './franchise-picker.html',
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => FranchisePicker), multi: true }],
})
export class FranchisePicker implements ControlValueAccessor, OnInit {
  readonly directory = inject(FranchiseDirectory);

  @Input() inputId = '';
  @Input() placeholder = '';
  @Input() ariaLabel = '';

  value = '';
  disabled = false;
  private onChange: (value: string) => void = () => undefined;
  private onTouched: () => void = () => undefined;

  ngOnInit(): void {
    this.directory.load();
  }

  /** The franchise was chosen (its id), cleared (empty) or an id was typed while the list is not available. */
  pick(value: string | null): void {
    this.value = value ?? '';
    this.onChange(this.value);
    this.onTouched();
  }

  retry(): void {
    this.directory.load(true);
  }

  writeValue(value: string | null): void {
    this.value = value ?? '';
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(disabled: boolean): void {
    this.disabled = disabled;
  }
}
