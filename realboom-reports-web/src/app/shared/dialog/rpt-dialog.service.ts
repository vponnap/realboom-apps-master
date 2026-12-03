import { Overlay, OverlayRef } from '@angular/cdk/overlay';
import { ComponentPortal } from '@angular/cdk/portal';
import { Injectable, Injector, Type, inject } from '@angular/core';
import { merge } from 'rxjs';
import { filter } from 'rxjs/operators';
import { RPT_DIALOG_CLASSES, RPT_DIALOG_ESCAPE_KEY } from './rpt-dialog.constants';
import { RPT_DIALOG_DATA, RptDialogConfig, RptDialogRef } from './rpt-dialog.types';

/**
 * Opens a component as a modal on a backdrop (CDK overlay, no Angular Material). The pane is a transparent,
 * shrink-to-fit holder: the dialog component draws its own Bootstrap card surface. The host page keeps its own scroll
 * and focus handling.
 */
@Injectable({ providedIn: 'root' })
export class RptDialogService {
  private readonly overlay = inject(Overlay);
  private readonly injector = inject(Injector);

  open<T, D = unknown, R = unknown>(component: Type<T>, config: RptDialogConfig<D> = {}): RptDialogRef<R> {
    const positionStrategy = config.dockEnd
      ? this.overlay.position().global().end('0').top('0')
      : this.overlay.position().global().centerHorizontally().centerVertically();
    const overlayRef: OverlayRef = this.overlay.create({
      positionStrategy,
      hasBackdrop: true,
      backdropClass: RPT_DIALOG_CLASSES.backdrop,
      panelClass: this.paneClasses(config),
      width: config.dockEnd ? (config.width ?? '350px') : config.width,
      maxWidth: config.maxWidth ?? '95vw',
      height: config.dockEnd ? '100%' : config.height,
      maxHeight: config.maxHeight ?? '95vh',
      scrollStrategy: this.overlay.scrollStrategies.block(),
    });
    const ref = new RptDialogRef<R>(() => overlayRef.dispose());
    const injector = Injector.create({
      parent: this.injector,
      providers: [
        { provide: RptDialogRef, useValue: ref },
        { provide: RPT_DIALOG_DATA, useValue: config.data },
      ],
    });
    overlayRef.attach(new ComponentPortal(component, null, injector));
    if (!config.disableClose) {
      merge(
        overlayRef.backdropClick(),
        overlayRef.keydownEvents().pipe(filter(e => e.key === RPT_DIALOG_ESCAPE_KEY)),
      ).subscribe(() => ref.close());
    }
    return ref;
  }

  private paneClasses(config: RptDialogConfig): string[] {
    const extra = config.panelClass ? [config.panelClass].flat() : [];
    return [
      RPT_DIALOG_CLASSES.scope,
      RPT_DIALOG_CLASSES.pane,
      ...(config.dockEnd ? [RPT_DIALOG_CLASSES.paneEnd] : []),
      ...extra,
    ];
  }
}
