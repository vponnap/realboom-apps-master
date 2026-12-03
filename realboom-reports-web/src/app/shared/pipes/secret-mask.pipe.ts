import { Pipe, PipeTransform } from '@angular/core';

@Pipe({ name: 'maskSecret', standalone: false })
export class MaskSecretPipe implements PipeTransform {
  transform(secret: string | null | undefined): string {
    if (!secret) {
      return '';
    }
    return secret.replace(/./g, '•');
  }
}
