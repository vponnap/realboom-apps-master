import {
  AfterViewInit,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  NgZone,
  OnChanges,
  OnDestroy,
  Output,
  SimpleChanges,
  ViewChild,
  inject,
} from '@angular/core';
import { CARTO_LIGHT_TILE_SOURCE } from './admin-map.constants';
import { AdminMap, AdminMapLayer, MapPoint } from './admin-map.models';
import { AdminMapService } from './admin-map.service';
import {
  AREA_MAP_DEFAULT_CENTER,
  AREA_MAP_DEFAULT_HEIGHT_PX,
  AREA_MAP_DEFAULT_ZOOM,
  AREA_MAP_FIT_MAX_ZOOM,
  AREA_MAP_FIT_PADDING,
  AREA_MAP_RESIZE_DELAY_MS,
  METERS_PER_KM,
} from './area-map.constants';
import { AreaMapShape } from './area-map.models';

/** A text label as a DOM node, so a name typed by a user can never be read as HTML by the map library. */
function textNode(text: string): HTMLElement {
  const span = document.createElement('span');
  span.textContent = text;
  return span;
}

/**
 * A map that draws a list of shapes (service areas, zones, a centre and its radius, picked points) and reports clicks.
 * Used by the Cities editor (draw a boundary, set a centre) and the Serviceability check (pick a point). It goes
 * through {@link AdminMapService}, so it draws with the same library (OpenStreetMap or Google) as the fare-engine map.
 */
@Component({
  selector: 'app-area-map',
  standalone: true,
  template: `<div #host class="area-map" role="application" [attr.aria-label]="ariaLabel || null" [style.height.px]="height"></div>`,
  styles: [':host { display: block; } .area-map { width: 100%; border-radius: 12px; overflow: hidden; border: 1px solid var(--bs-border-color, #dee2e6); }'],
})
export class AreaMap implements AfterViewInit, OnChanges, OnDestroy {
  private readonly maps = inject(AdminMapService);
  private readonly zone = inject(NgZone);

  /** First view; later changes are ignored (use `fitPoints` to move the view). */
  @Input() center: MapPoint = AREA_MAP_DEFAULT_CENTER;
  @Input() zoom = AREA_MAP_DEFAULT_ZOOM;
  @Input() shapes: readonly AreaMapShape[] = [];
  /** When a new non-empty list arrives, the view is fitted to it. */
  @Input() fitPoints: readonly MapPoint[] = [];
  @Input() height = AREA_MAP_DEFAULT_HEIGHT_PX;
  @Input() ariaLabel = '';
  /** The position the user clicked. */
  @Output() readonly pointClick = new EventEmitter<MapPoint>();

  @ViewChild('host', { static: true }) private host!: ElementRef<HTMLElement>;
  private map: AdminMap | null = null;
  private layer: AdminMapLayer | null = null;
  private destroyed = false;

  ngAfterViewInit(): void {
    void this.maps.create(this.host.nativeElement, { center: this.center, zoom: this.zoom, tiles: CARTO_LIGHT_TILE_SOURCE }).then((map) => {
      if (this.destroyed) {
        map.destroy();
        return;
      }
      this.map = map;
      this.layer = map.createLayer();
      map.onClick((point) => this.zone.run(() => this.pointClick.emit(point)));
      this.draw();
      this.fit();
      setTimeout(() => this.map?.resize(), AREA_MAP_RESIZE_DELAY_MS);
    });
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!this.map) return;
    if (changes['shapes']) this.draw();
    if (changes['fitPoints']) this.fit();
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.map?.destroy();
    this.map = null;
    this.layer = null;
  }

  /** True once the map library has drawn the map. */
  get ready(): boolean {
    return this.map !== null;
  }

  private draw(): void {
    const layer = this.layer;
    if (!layer) return;
    layer.clear();
    for (const shape of this.shapes) {
      switch (shape.kind) {
        case 'polygon':
          if (shape.points.length >= 3) layer.addPolygon(shape.points, shape.style, shape.label ? { popup: textNode(shape.label) } : {});
          break;
        case 'circle':
          if (shape.radiusKm > 0) layer.addCircle(shape.center, shape.radiusKm * METERS_PER_KM, shape.style);
          break;
        case 'marker':
          layer.addMarker(
            shape.point,
            shape.style,
            shape.label ? { tooltip: textNode(shape.label), permanentTooltip: !!shape.permanent } : {},
          );
          break;
      }
    }
  }

  private fit(): void {
    if (this.map && this.fitPoints.length) {
      this.map.fitBounds(this.fitPoints, { padding: AREA_MAP_FIT_PADDING, maxZoom: AREA_MAP_FIT_MAX_ZOOM });
    }
  }
}
