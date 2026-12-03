import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class DocumentUrlService {
  resolve(url?: string | null): string {
    if (!url) return '';
    if (/^https?:\/\//i.test(url) || url.startsWith('blob:') || url.startsWith('data:')) {
      return url;
    }
    if (url.startsWith('/documents/')) {
      return `${environment.apiUrl}${url}`;
    }
    if (url.startsWith('documents/')) {
      return `${environment.apiUrl}/${url}`;
    }
    return url;
  }
}
