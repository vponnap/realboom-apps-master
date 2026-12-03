import { Pipe, PipeTransform, inject } from '@angular/core';
import { PersonNameService } from './person-name.service';

/**
 * `{{ userId | personName }}`: the person's name once it is known, the id until then (and when there is no name).
 * Impure on purpose: the name arrives after the screen is drawn.
 */
@Pipe({ name: 'personName', standalone: false, pure: false })
export class PersonNamePipe implements PipeTransform {
  private readonly names = inject(PersonNameService);

  transform(userId: string | null | undefined): string {
    if (!userId) return '';
    this.names.want(userId);
    return this.names.nameOf(userId) ?? userId;
  }
}
