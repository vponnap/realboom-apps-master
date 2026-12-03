import { Pipe, PipeTransform, inject } from '@angular/core';
import { FranchiseDirectory } from './franchise-directory.service';

/**
 * A franchise id shown as its code ({@code {{ row.franchiseId | franchiseCode }}} gives RBM-00002), the id itself while the code is not
 * known. Impure on purpose: the list of franchises is read after the first render, and the text must follow it.
 */
@Pipe({ name: 'franchiseCode', standalone: false, pure: false })
export class FranchiseCodePipe implements PipeTransform {
  private readonly directory = inject(FranchiseDirectory);

  transform(unitId: string | null | undefined): string {
    return this.directory.codeOf(unitId);
  }
}
