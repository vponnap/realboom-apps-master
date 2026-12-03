import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { ItemsRoutingModule } from './items-routing-module';
import { Items } from './items';
import { ItemFormDialog } from './item-form-dialog/item-form-dialog';
import { ItemDetailDialog } from './item-detail-dialog/item-detail-dialog';

@NgModule({
  declarations: [Items, ItemFormDialog, ItemDetailDialog],
  imports: [SharedModule, ItemsRoutingModule],
})
export class ItemsModule {}
