import { Component, inject } from '@angular/core';
import { BrandingService } from '../../core/services/branding.service';
import { FAQ_KEYS } from './help.constants';
import { ContactChannel, contactChannels } from './help.helpers';

/** Help and support: the common questions, how to reach the team (from the branding JSON) and the policies. */
@Component({
  selector: 'app-help',
  templateUrl: './help.html',
  styleUrl: './help.scss',
  standalone: false,
})
export class Help {
  private readonly branding = inject(BrandingService).branding;

  readonly faqKeys = FAQ_KEYS;
  readonly channels: ContactChannel[] = contactChannels(this.branding);
}
