import { ChangeDetectorRef, Component, Inject, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import {
  CreateChildLocationRequest, CreateSiteRequest, LegalEntity,
} from '../../shared/models/models';
import {
  HazmatClass, LocationLevel, LocationType, MixingRule, TemperatureBand,
  HAZMAT_CLASSES, LOCATION_LEVELS, LOCATION_TYPES, MIXING_RULES, TEMPERATURE_BANDS,
} from '../../shared/models/enums';

export type LocationFormDialogData =
  | { mode: 'site' }
  | { mode: 'location'; parentId: string; siteId: string };

@Component({
  selector: 'app-location-form-dialog',
  templateUrl: './location-form-dialog.html',
  styleUrls: ['./location-form-dialog.scss'],
  standalone: false,
})
export class LocationFormDialog implements OnInit {
  loading = false;

  legalEntities: LegalEntity[] = [];
  legalEntitiesLoading = false;

  form!: FormGroup;

  readonly locationLevels = LOCATION_LEVELS;
  readonly locationTypes = LOCATION_TYPES;
  readonly mixingRules = MIXING_RULES;
  readonly temperatureBands = TEMPERATURE_BANDS;
  readonly hazmatClasses = HAZMAT_CLASSES;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    public dialogRef: MatDialogRef<LocationFormDialog>,
    @Inject(MAT_DIALOG_DATA) public data: LocationFormDialogData,
  ) {}

  get isSiteMode(): boolean {
    return this.data.mode === 'site';
  }

  ngOnInit(): void {
    if (this.isSiteMode) {
      this.form = this.fb.group({
        code: ['', [Validators.required]],
        name: ['', [Validators.required]],
        legalEntityId: ['', [Validators.required]],
        timezone: ['', [Validators.required]],
      });
      this.fetchLegalEntities();
    } else {
      this.form = this.fb.group({
        code: ['', [Validators.required]],
        name: ['', [Validators.required]],
        level: ['AISLE', [Validators.required]],
        locationType: ['STORAGE', [Validators.required]],
        pickSequence: [''],
        capacityWeight: [''],
        capacityVolume: [''],
        mixingRule: ['ANY', [Validators.required]],
        temperatureBand: ['AMBIENT', [Validators.required]],
        hazmatAllowed: [[] as HazmatClass[]],
        pickable: [true],
        countable: [true],
      });
    }
  }

  hasError(field: string, error: string): boolean {
    const ctrl = this.form.get(field);
    return !!(ctrl && ctrl.touched && ctrl.hasError(error));
  }

  fetchLegalEntities(): void {
    this.legalEntitiesLoading = true;
    this.api.get<LegalEntity[]>('/v1/legal-entities').subscribe({
      next: (data) => {
        this.legalEntities = data || [];
        this.legalEntitiesLoading = false;
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.legalEntitiesLoading = false;
        this.notify.error(this.getErrorMessage(err, 'Failed to load legal entities'));
        this.cdr.detectChanges();
      },
    });
  }

  cancel(): void {
    this.dialogRef.close(false);
  }

  submit(): void {
    if (this.form.invalid || this.loading) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.isSiteMode) {
      this.submitSite();
    } else {
      this.submitLocation();
    }
  }

  private submitSite(): void {
    const v = this.form.value;
    const payload: CreateSiteRequest = {
      code: v.code.trim().toUpperCase(),
      name: v.name.trim(),
      legalEntityId: v.legalEntityId,
      timezone: v.timezone.trim(),
    };
    this.loading = true;
    this.api.post<any>('/v1/sites', payload).subscribe({
      next: () => {
        this.notify.success('Site created');
        this.loading = false;
        this.dialogRef.close(true);
      },
      error: (err) => {
        this.notify.error(this.getErrorMessage(err, 'Failed to create site'));
        this.loading = false;
        this.cdr.detectChanges();
      },
    });
  }

  private submitLocation(): void {
    const data = this.data as { mode: 'location'; parentId: string; siteId: string };
    const v = this.form.value;
    const payload: CreateChildLocationRequest = {
      parentId: data.parentId,
      code: v.code.trim().toUpperCase(),
      name: v.name.trim(),
      level: v.level as LocationLevel,
      locationType: v.locationType as LocationType,
      pickSequence: this.toNumberOrNull(v.pickSequence),
      capacityWeight: this.toNumberOrNull(v.capacityWeight),
      capacityVolume: this.toNumberOrNull(v.capacityVolume),
      mixingRule: v.mixingRule as MixingRule,
      temperatureBand: v.temperatureBand as TemperatureBand,
      hazmatAllowed: (v.hazmatAllowed || []) as HazmatClass[],
      pickable: !!v.pickable,
      countable: !!v.countable,
    };
    this.loading = true;
    this.api.post<any>('/v1/locations', payload).subscribe({
      next: () => {
        this.notify.success('Location created');
        this.loading = false;
        this.dialogRef.close(true);
      },
      error: (err) => {
        this.notify.error(this.getErrorMessage(err, 'Failed to create location'));
        this.loading = false;
        this.cdr.detectChanges();
      },
    });
  }

  private toNumberOrNull(value: string | number | null | undefined): number | null {
    if (value === null || value === undefined || value === '') return null;
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : null;
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
