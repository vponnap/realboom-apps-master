import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ConfigFaqs } from './faqs';
import { ConfigFaqsRoutingModule } from './faqs-routing-module';

/** FAQs (Rider_ConfigService `/config/faqs`). */
@NgModule({
  declarations: [ConfigFaqs],
  imports: [SharedModule, SharedUiModule, ConfigFaqsRoutingModule],
})
export class ConfigFaqsModule {}
