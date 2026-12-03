import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { VendorsRoutingModule } from './vendors-routing-module';
import { Vendors } from './vendors';
import { VendorDetailDialog } from './vendor-detail-dialog/vendor-detail-dialog';

@NgModule({
  declarations: [Vendors, VendorDetailDialog],
  imports: [SharedModule, VendorsRoutingModule],
})
export class VendorsModule {}
