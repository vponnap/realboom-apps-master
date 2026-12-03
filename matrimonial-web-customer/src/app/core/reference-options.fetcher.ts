import { inject } from '@angular/core';
import { RouReferenceFetcher, RouReferencePage } from 'rou-shared-lib';
import { PUBLIC_OPTIONS_PAGE_SIZE, PUBLIC_OPTIONS_PATH } from './constants/reference-lists.constants';
import { ApiService } from './services/api.service';

/**
 * How this app reads a reference list for rou-shared-lib's RouReferenceOptionsService: the public endpoint of the matrimony API
 * (it needs no token, so it serves the sign-up form and the signed-in screens alike). A state or city is read under its parent.
 */
export function referenceFetcher(): RouReferenceFetcher {
  const api = inject(ApiService);
  return (category, parentValue) =>
    api.get<RouReferencePage>(PUBLIC_OPTIONS_PATH, { category, parentValue, page: 0, size: PUBLIC_OPTIONS_PAGE_SIZE });
}
