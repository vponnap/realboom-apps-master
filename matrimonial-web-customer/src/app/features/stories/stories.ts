import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { STORY_STATUS_TONES, STORY_TABS, STORY_TEXT_MAX, STORY_TITLE_MAX } from './stories.constants';
import { StoryPartner, StoryTab, SuccessStory } from './stories.models';
import { StoriesService } from './stories.service';

/** Success stories: read the wall, see your own and their review state, and share your own story about a matched member. */
@Component({
  selector: 'app-stories',
  templateUrl: './stories.html',
  styleUrl: './stories.scss',
  standalone: false,
})
export class Stories implements OnInit {
  private readonly service = inject(StoriesService);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly tabs = STORY_TABS;
  readonly tones = STORY_STATUS_TONES;
  readonly titleMax = STORY_TITLE_MAX;
  readonly textMax = STORY_TEXT_MAX;

  readonly form = this.fb.nonNullable.group({
    partnerProfileId: ['', Validators.required],
    title: ['', [Validators.required, Validators.maxLength(STORY_TITLE_MAX)]],
    story: ['', [Validators.required, Validators.maxLength(STORY_TEXT_MAX)]],
  });

  tab: StoryTab = 'wall';
  items: SuccessStory[] = [];
  page = 0;
  hasMore = false;
  loading = true;
  failed = false;
  composing = false;
  saving = false;
  partners: StoryPartner[] = [];
  partnersLoaded = false;

  ngOnInit(): void {
    this.load(0);
  }

  setTab(tab: StoryTab): void {
    if (this.tab === tab) return;
    this.tab = tab;
    this.load(0);
  }

  load(page: number): void {
    this.loading = true;
    this.failed = false;
    this.service
      .list(this.tab, page)
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (result) => {
          this.items = page === 0 ? result.content : [...this.items, ...result.content];
          this.page = page;
          this.hasMore = !result.last;
        },
        error: () => (this.failed = true),
      });
  }

  /** Opens the form and, the first time, looks up the members a story can be about. */
  compose(): void {
    this.composing = true;
    if (this.partnersLoaded) return;
    this.service.partners().subscribe({
      next: (partners) => {
        this.partners = partners;
        this.partnersLoaded = true;
        this.cdr.markForCheck();
      },
      error: () => this.toast.error(this.translate.instant('customerApp.stories.errors.partners')),
    });
  }

  cancel(): void {
    this.composing = false;
    this.form.reset({ partnerProfileId: '', title: '', story: '' });
  }

  submit(): void {
    if (this.saving) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    const value = this.form.getRawValue();
    this.service
      .submit({ partnerProfileId: value.partnerProfileId, title: value.title.trim(), story: value.story.trim() })
      .pipe(finalize(() => { this.saving = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.toast.success(this.translate.instant('customerApp.stories.submitted'));
          this.cancel();
          this.tab = 'mine';
          this.load(0);
        },
        error: () => this.toast.error(this.translate.instant('customerApp.stories.errors.submit')),
      });
  }

  get storyLength(): number {
    return this.form.controls.story.value.length;
  }

  trackStory(_: number, story: SuccessStory): string {
    return story.id;
  }
}
