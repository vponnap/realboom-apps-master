import { Component, Input } from '@angular/core';

@Component({
  selector: 'app-page-header',
  templateUrl: './page-header.html',
  styleUrl: './page-header.scss',
  standalone: false,
})
export class PageHeader {
  @Input() kicker = '';
  @Input() title = '';
  @Input() subtitle = '';
  @Input() lastUpdated: Date | null = null;
  @Input() loading = false;
}
