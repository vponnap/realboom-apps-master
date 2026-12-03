import {
  Component, DestroyRef, ElementRef, OnInit, computed, effect, inject, input, model, output, signal, untracked, viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouPrivilegeAccessService, RouTimezoneService } from 'rou-shared-lib';
import { REPORTS_PRIVILEGES } from '../../../core/constants/reports-privileges.constants';
import { HtmlTemplateGuide, HtmlTemplateVariable } from '../../../shared/html-template.model';
import { PostService } from '../../../shared/service/post.service';
import { ToastService } from '../../../shared/service/toast.service';
import {
  HTML_AVAILABLE_ANYWHERE,
  HTML_DEFAULT_ORIENTATION,
  HTML_DEFAULT_PAPER_SIZE,
  HTML_EDITOR_INDENT,
  HTML_EDITOR_KEYS,
  HTML_FIELD_BODY,
  HTML_FIELD_LABEL_KEYS,
  HTML_FIELD_ORIENTATION,
  HTML_FIELD_PAPER_SIZE,
  HTML_HINT_EXAMPLES,
  HTML_ORIENTATION_KEYS,
  HTML_ORIENTATIONS,
  HTML_PAPER_SIZES,
  HTML_SIZE_WARNING_RATIO,
  HTML_TEMPLATE_ERROR_FALLBACK_KEY,
  HTML_TEMPLATE_TEXT_KEYS,
  HTML_VARIABLE_TYPE_KEYS,
  HTML_WARNING_CODE_KEYS,
  HtmlCodeKeyMap,
} from './html-template.constants';
import {
  buildHtmlPreviewRequest,
  fieldErrorsFor,
  formatBytes,
  HtmlTemplateDraft,
  insertAtCursor,
  isBlank,
  lineNumberText,
  otherFieldErrors,
  placeholderLabel,
  placeholderSnippet,
  sectionLabel,
  utf8ByteLength,
} from './html-template.helpers';
import { HtmlTemplatePreviewService } from './html-template-preview.service';

/** Size state of the body against the server's limit. */
export type HtmlBodySizeState = 'ok' | 'warn' | 'over';

let nextEditorId = 0;

/**
 * Two-pane workspace of an HTML report template: a monospace code editor (line numbers, Tab indents, placeholder
 * reference, starter template, page settings) and the PDF preview with the checks of the latest render. The body and
 * page settings are two-way bound to the form that owns the template; previews go through the
 * HtmlTemplatePreviewService the form provides (so the form can block Save on the same findings).
 */
@Component({
  selector: 'app-html-template-editor',
  templateUrl: './html-template-editor.component.html',
  styleUrl: './html-template-editor.component.scss',
  standalone: false,
})
export class HtmlTemplateEditorComponent implements OnInit {
  readonly body = model<string>('');
  readonly paperSize = model<string>(HTML_DEFAULT_PAPER_SIZE);
  readonly orientation = model<string>(HTML_DEFAULT_ORIENTATION);
  /** IANA zone for {{generatedAt}}, '' = the report's own zone. */
  readonly timeZone = model<string>('');
  readonly productName = input<string>('');
  readonly templateName = input<string>('');
  /** The body size limit of the starter response, once known (the form blocks Save above it). */
  readonly maxBytesChange = output<number | null>();

  readonly preview = inject(HtmlTemplatePreviewService);
  private readonly post = inject(PostService);
  private readonly privilegeAccess = inject(RouPrivilegeAccessService);
  private readonly appDialog = inject(RouAppDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toaster = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  /** Privilege codes the template reads. */
  readonly privileges = REPORTS_PRIVILEGES;
  /** Preview controls (and the automatic preview) need the preview privilege. */
  readonly canPreview = this.privilegeAccess.can(REPORTS_PRIVILEGES.htmlTemplatePreviewCreate);
  /** Starter template and placeholder reference need the guide privilege. */
  readonly canUseGuide = this.privilegeAccess.can(REPORTS_PRIVILEGES.htmlTemplateGuideRead);

  /** Code -> translation key maps the template reads (a code without a key is shown as is). */
  readonly typeKeys: HtmlCodeKeyMap = HTML_VARIABLE_TYPE_KEYS;
  readonly orientationKeys: HtmlCodeKeyMap = HTML_ORIENTATION_KEYS;
  readonly warningKeys: HtmlCodeKeyMap = HTML_WARNING_CODE_KEYS;
  readonly fieldKeys: HtmlCodeKeyMap = HTML_FIELD_LABEL_KEYS;
  readonly examples = HTML_HINT_EXAMPLES;
  readonly fallbackErrorKey = HTML_TEMPLATE_ERROR_FALLBACK_KEY;
  readonly tooLargeKey = HTML_TEMPLATE_TEXT_KEYS.tooLarge;
  readonly anywhere = HTML_AVAILABLE_ANYWHERE;
  /** Unique ids for label/aria wiring (several editors may exist in tests). */
  readonly ids = (() => {
    const n = ++nextEditorId;
    return { code: `hte-code-${n}`, hint: `hte-hint-${n}`, paper: `hte-paper-${n}`, orientation: `hte-orientation-${n}`, zone: `hte-zone-${n}`, vars: `hte-vars-${n}`, auto: `hte-auto-${n}` };
  })();

  readonly guide = signal<HtmlTemplateGuide | null>(null);
  readonly guideLoading = signal(false);
  readonly showPlaceholders = signal(false);
  readonly autoPreview = signal(true);

  readonly paperSizes = computed<readonly string[]>(() => this.guide()?.paperSizes?.length ? this.guide()!.paperSizes : HTML_PAPER_SIZES);
  readonly orientations = computed<readonly string[]>(() => this.guide()?.orientations?.length ? this.guide()!.orientations : HTML_ORIENTATIONS);
  private readonly baseZones: readonly string[] = inject(RouTimezoneService).supportedTimezones();
  /** Zones offered: the supported list, plus the stored one when the browser does not list it. */
  readonly zones = computed<readonly string[]>(() => {
    const zone = this.timeZone();
    return zone && !this.baseZones.includes(zone) ? [zone, ...this.baseZones] : this.baseZones;
  });
  readonly variables = computed<HtmlTemplateVariable[]>(() => this.guide()?.variables ?? []);

  readonly lineNumbers = computed(() => lineNumberText(this.body()));
  readonly bodyBlank = computed(() => isBlank(this.body()));
  readonly bytes = computed(() => utf8ByteLength(this.body()));
  readonly maxBytes = computed<number | null>(() => this.guide()?.maxBodyBytes || null);
  readonly sizeState = computed<HtmlBodySizeState>(() => {
    const max = this.maxBytes();
    if (!max) return 'ok';
    if (this.bytes() > max) return 'over';
    return this.bytes() >= max * HTML_SIZE_WARNING_RATIO ? 'warn' : 'ok';
  });
  readonly sizeText = computed(() => formatBytes(this.bytes()));
  readonly maxText = computed(() => (this.maxBytes() ? formatBytes(this.maxBytes()) : ''));

  readonly bodyErrors = computed(() => fieldErrorsFor(this.preview.issues().fieldErrors, HTML_FIELD_BODY));
  readonly paperErrors = computed(() => fieldErrorsFor(this.preview.issues().fieldErrors, HTML_FIELD_PAPER_SIZE));
  readonly orientationErrors = computed(() => fieldErrorsFor(this.preview.issues().fieldErrors, HTML_FIELD_ORIENTATION));
  readonly otherErrors = computed(() => otherFieldErrors(this.preview.issues().fieldErrors));
  readonly hasChecks = computed(() => {
    const issues = this.preview.issues();
    return issues.removals.length + issues.hints.length + this.otherErrors().length > 0;
  });

  private readonly codeArea = viewChild<ElementRef<HTMLTextAreaElement>>('codeArea');
  private readonly gutter = viewChild<ElementRef<HTMLElement>>('gutter');
  /** Escape was pressed: the next Tab moves focus out of the editor instead of indenting. */
  private tabReleased = false;

  constructor() {
    // Automatic preview: any change of the body or page settings re-previews after the typing pause.
    effect(() => {
      const draft: HtmlTemplateDraft = {
        htmlBody: this.body(),
        paperSize: this.paperSize(),
        orientation: this.orientation(),
        timeZone: this.timeZone(),
        productName: untracked(this.productName),
        templateName: untracked(this.templateName),
        description: '',
      };
      const auto = this.autoPreview();
      untracked(() => {
        this.preview.noteEdit();
        if (!this.canPreview) return;
        if (auto) {
          this.preview.schedule(buildHtmlPreviewRequest(draft));
        } else if (this.preview.status() === 'pending') {
          this.preview.cancel();
        }
      });
    });
  }

  ngOnInit(): void {
    if (this.canUseGuide) {
      this.fetchGuide();
    }
  }

  /** Previews now with the current body and settings. */
  previewNow(): void {
    this.preview.run(buildHtmlPreviewRequest(this.currentDraft()));
  }

  onCodeInput(event: Event): void {
    this.body.set((event.target as HTMLTextAreaElement).value);
  }

  /** Tab indents with two spaces; Escape then Tab leaves the editor (keyboard users are never trapped). */
  onCodeKeydown(event: KeyboardEvent): void {
    if (event.key === HTML_EDITOR_KEYS.escape) {
      this.tabReleased = true;
      return;
    }
    if (event.key !== HTML_EDITOR_KEYS.tab) {
      this.tabReleased = false;
      return;
    }
    if (this.tabReleased || event.shiftKey || event.ctrlKey || event.altKey || event.metaKey) {
      this.tabReleased = false;
      return;
    }
    event.preventDefault();
    this.insertAtCaret(HTML_EDITOR_INDENT);
  }

  /** Keeps the line numbers aligned with the scrolled code. */
  onCodeScroll(): void {
    const code = this.codeArea()?.nativeElement;
    const gutter = this.gutter()?.nativeElement;
    if (code && gutter) {
      gutter.scrollTop = code.scrollTop;
    }
  }

  onPaperSizeChange(event: Event): void {
    this.paperSize.set((event.target as HTMLSelectElement).value);
  }

  onOrientationChange(event: Event): void {
    this.orientation.set((event.target as HTMLSelectElement).value);
  }

  onTimeZoneChange(event: Event): void {
    this.timeZone.set((event.target as HTMLSelectElement).value);
  }

  onAutoPreviewChange(event: Event): void {
    this.autoPreview.set((event.target as HTMLInputElement).checked);
  }

  togglePlaceholders(): void {
    this.showPlaceholders.update((open) => !open);
  }

  /** Replaces the body with the starter template; asks first when the editor is not empty. */
  insertStarter(): void {
    const apply = (guide: HtmlTemplateGuide): void => {
      if (isBlank(this.body())) {
        this.replaceBody(guide.starterHtml);
        return;
      }
      this.appDialog.confirm({
        title: this.t(HTML_TEMPLATE_TEXT_KEYS.starterTitle),
        message: this.t(HTML_TEMPLATE_TEXT_KEYS.starterMessage),
        confirmText: this.t(HTML_TEMPLATE_TEXT_KEYS.starterConfirm),
        cancelText: this.t(HTML_TEMPLATE_TEXT_KEYS.starterCancel),
        variant: 'warning',
      }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((confirmed) => {
        if (confirmed) {
          this.replaceBody(guide.starterHtml);
        }
      });
    };
    const loaded = this.guide();
    if (loaded) {
      apply(loaded);
    } else {
      this.fetchGuide(apply);
    }
  }

  /** Inserts a placeholder (a section for lists and flags) at the cursor. */
  insertPlaceholder(variable: HtmlTemplateVariable): void {
    this.insertAtCaret(placeholderSnippet(variable));
  }

  /** Copies a placeholder to the clipboard. */
  copyPlaceholder(variable: HtmlTemplateVariable): void {
    const text = placeholderSnippet(variable);
    const clipboard: Clipboard | undefined = navigator.clipboard;
    if (!clipboard?.writeText) {
      this.toaster.error(this.t(HTML_TEMPLATE_TEXT_KEYS.copyFailed), text);
      return;
    }
    clipboard.writeText(text).then(
      () => this.toaster.success(this.t(HTML_TEMPLATE_TEXT_KEYS.copied), text),
      () => this.toaster.error(this.t(HTML_TEMPLATE_TEXT_KEYS.copyFailed), text),
    );
  }

  /** A byte count for people. */
  bytesText(bytes: number): string {
    return formatBytes(bytes);
  }

  /** `{{name}}` as shown in the reference. */
  label(variable: HtmlTemplateVariable): string {
    return placeholderLabel(variable);
  }

  /** `{{#rows}}` for an "available inside" label. */
  section(name: string): string {
    return sectionLabel(name);
  }

  /** Joins names with the language's list separator. */
  joinNames(names: readonly string[], separator: string): string {
    return names.join(separator);
  }

  private replaceBody(text: string): void {
    this.body.set(text);
    const code = this.codeArea()?.nativeElement;
    if (code) {
      code.value = text;
      code.focus();
      code.setSelectionRange(0, 0);
      code.scrollTop = 0;
      this.onCodeScroll();
    }
  }

  private insertAtCaret(text: string): void {
    const code = this.codeArea()?.nativeElement;
    const edit = insertAtCursor(this.body(), code?.selectionStart, code?.selectionEnd, text);
    this.body.set(edit.value);
    if (code) {
      code.value = edit.value;
      code.focus();
      code.setSelectionRange(edit.caret, edit.caret);
    }
  }

  private fetchGuide(then?: (guide: HtmlTemplateGuide) => void): void {
    this.guideLoading.set(true);
    this.post.htmlTemplateStarter().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (answer) => {
        this.guideLoading.set(false);
        const guide = answer?.success ? answer.responseObject : null;
        if (guide) {
          this.guide.set(guide);
          this.maxBytesChange.emit(guide.maxBodyBytes || null);
          then?.(guide);
        }
      },
      // PostService already shows the server's message as a toast; the editor keeps its fallbacks.
      error: () => this.guideLoading.set(false),
    });
  }

  private currentDraft(): HtmlTemplateDraft {
    return {
      htmlBody: this.body(),
      paperSize: this.paperSize(),
      orientation: this.orientation(),
      timeZone: this.timeZone(),
      productName: this.productName(),
      templateName: this.templateName(),
      description: '',
    };
  }

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(key, params);
  }
}
