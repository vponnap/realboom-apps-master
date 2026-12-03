import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { of, Subject, throwError } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../api-enum';
import { PostService } from '../service/post.service';
import { SharedModule } from '../shared.module';
import { DocUploadComponent } from './doc-upload.component';

type Spy = ReturnType<typeof vi.fn>;

function fileInput(name: string, type: string, size = 10): HTMLInputElement {
  const input = document.createElement('input');
  input.type = 'file';
  const file = new File(['x'.repeat(size)], name, { type });
  Object.defineProperty(input, 'files', { value: [file] });
  return input;
}

describe('DocUploadComponent', () => {
  let fixture: ComponentFixture<DocUploadComponent>;
  let c: DocUploadComponent;
  let post: { uploadFile: Spy };
  let rejected: string[];
  let uploaded: unknown[];
  const root = () => fixture.nativeElement as HTMLElement;

  async function open(inputs: Partial<DocUploadComponent> = {}, privileges: string[] = [REPORTS_PRIVILEGES.fileUploadCreate]): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    post = { uploadFile: vi.fn(() => of({ responseObject: { fileName: 'a.pdf', filePath: '/a.pdf' } })) };
    TestBed.configureTestingModule({
      imports: [SharedModule, TranslateModule.forRoot()],
      providers: [{ provide: PostService, useValue: post }],
    });
    fixture = TestBed.createComponent(DocUploadComponent);
    c = fixture.componentInstance;
    Object.assign(c, { productName: 'P1', ...inputs });
    rejected = [];
    uploaded = [];
    c.rejected.subscribe((m) => rejected.push(m));
    c.uploaded.subscribe((m) => uploaded.push(m));
    fixture.detectChanges(false);
    await fixture.whenStable();
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  describe('rendering', () => {
    it('shows the shared drop area with the default label, the accepted types and a required mark', async () => {
      await open({ accept: '.pdf', isRequired: true });
      expect(root().querySelector('rou-file-drop .rou-drop')).toBeTruthy();
      expect(root().querySelector('.rou-drop__label')?.textContent).toContain('reports.common.docUpload.attachFile');
      expect(root().querySelector('.rou-drop__hint')?.textContent).toContain('.pdf');
      expect(root().querySelector('.rou-drop__required')).toBeTruthy();
    });

    it('is full size by default and single-row in the opt-in compact mode; lists array accept types', async () => {
      await open({ accept: '.pem' });
      expect(root().querySelector('.rou-drop--compact')).toBeNull();
      fixture.destroy();
      TestBed.resetTestingModule();
      await open({ accept: ['.pem', 'application/x-pem-file'], compact: true });
      expect(root().querySelector('.rou-drop--compact')).toBeTruthy();
      expect(root().querySelector('.rou-drop__hint')?.textContent).toContain('.pem, application/x-pem-file');
    });

    it('shows a custom label and no required mark when optional', async () => {
      await open({ label: 'Upload logo' });
      expect(root().textContent).toContain('Upload logo');
      expect(root().querySelector('.rou-drop__required')).toBeNull();
    });

    it('hides the picker without the upload privilege', async () => {
      await open({}, ['OTHER']);
      expect(root().querySelector('rou-file-drop')).toBeNull();
    });

    it('opens its own file dialog from the choose button', async () => {
      await open();
      const input = root().querySelector<HTMLInputElement>('input[type="file"]')!;
      const click = vi.spyOn(input, 'click').mockImplementation(() => undefined);
      root().querySelector<HTMLButtonElement>('.rou-drop__choose')!.click();
      expect(click).toHaveBeenCalledTimes(1);
    });

    it('uploads a file dropped on the drop area, with the same checks as a chosen one', async () => {
      await open({ accept: '.pdf' });
      const zone = root().querySelector<HTMLElement>('.rou-drop')!;
      const drop = (file: File): void => {
        const event = new Event('drop', { cancelable: true });
        Object.defineProperty(event, 'dataTransfer', { value: { files: [file] } });
        zone.dispatchEvent(event);
      };
      drop(new File(['x'], 'a.txt', { type: 'text/plain' }));
      expect(post.uploadFile).not.toHaveBeenCalled();
      expect(rejected).toEqual(['reports.common.docUpload.invalidType']);
      drop(new File(['x'], 'a.pdf', { type: 'application/pdf' }));
      expect(post.uploadFile).toHaveBeenCalledTimes(1);
      expect(uploaded).toHaveLength(1);
      c.disabled = true;
      c.onFilesPicked([new File(['x'], 'b.pdf', { type: 'application/pdf' })]);
      c.disabled = false;
      c.onFilesPicked([]);
      expect(post.uploadFile).toHaveBeenCalledTimes(1);
    });

    it('shows the file chip for existing data and removes it', async () => {
      await open();
      const removed = vi.fn();
      c.removed.subscribe(removed);
      c.data = { fileName: 'existing.xlsx' } as never;
      await refresh(fixture);
      expect(root().querySelector('.upload-file-name')?.textContent).toBe('existing.xlsx');
      root().querySelector<HTMLButtonElement>('#dwld button')!.click();
      expect(removed).toHaveBeenCalledTimes(1);
      expect(c.empty).toBe(true);
      await refresh(fixture);
      expect(root().querySelector('.upload-box')).toBeTruthy();
    });

    it('clears the display when the data input is emptied and has no remove button when disabled', async () => {
      await open();
      c.data = { fileName: 'x' } as never;
      c.disabled = true;
      await refresh(fixture);
      expect(root().querySelector('#dwld button')).toBeNull();
      expect(root().querySelector('#dwld')?.getAttribute('aria-disabled')).toBe('true');
      c.data = undefined as never;
      expect(c.empty).toBe(true);
      expect(c.value).toBeUndefined();
    });
  });

  describe('uploading', () => {
    it('posts the file with the product name and reports the stored file', async () => {
      await open({ accept: '.pdf' });
      c.uploadFile({ target: fileInput('a.pdf', 'application/pdf') } as unknown as Event);
      const [path, form] = post.uploadFile.mock.calls[0];
      expect(path).toBe(APIPath.FILE_UPLOAD);
      expect((form as FormData).get('productName')).toBe('P1');
      expect((form as FormData).get('fileName')).toBe('a.pdf');
      expect(uploaded).toEqual([{ fileName: 'a.pdf', filePath: '/a.pdf' }]);
      expect(c.empty).toBe(false);
      expect(c.loading).toBe(false);
    });

    it('ignores an answer without a stored file', async () => {
      await open();
      post.uploadFile.mockReturnValue(of({}));
      c.uploadFile({ target: fileInput('a.pdf', 'application/pdf') } as unknown as Event);
      expect(uploaded).toEqual([]);
      expect(c.empty).toBe(true);
    });

    it('shows the loading flag while the call runs and rejects on failure', async () => {
      await open();
      const pending = new Subject<unknown>();
      post.uploadFile.mockReturnValue(pending);
      c.uploadFile({ target: fileInput('a.pdf', 'application/pdf') } as unknown as Event);
      expect(c.loading).toBe(true);
      pending.error(new Error('down'));
      expect(c.loading).toBe(false);
      expect(rejected).toEqual(['reports.common.docUpload.uploadFailed']);
      post.uploadFile.mockReturnValue(throwError(() => new Error('x')));
      c.uploadFile({ target: fileInput('b.pdf', 'application/pdf') } as unknown as Event);
      expect(rejected.length).toBe(2);
    });

    it('does nothing when disabled or when no file was picked', async () => {
      await open({ disabled: true });
      c.uploadFile({ target: fileInput('a.pdf', 'application/pdf') } as unknown as Event);
      expect(post.uploadFile).not.toHaveBeenCalled();
      c.disabled = false;
      const empty = document.createElement('input');
      c.uploadFile({ target: empty } as unknown as Event);
      expect(post.uploadFile).not.toHaveBeenCalled();
    });

    it('rejects a file that is too large and clears the input', async () => {
      await open({ maxSizeMB: 1 });
      const input = fileInput('big.pdf', 'application/pdf', 2 * 1024 * 1024);
      c.uploadFile({ target: input } as unknown as Event);
      expect(rejected).toEqual(['reports.common.docUpload.tooLarge']);
      expect(input.value).toBe('');
      expect(post.uploadFile).not.toHaveBeenCalled();
    });
  });

  describe('accepted file types', () => {
    it.each([
      ['a string of extensions', '.pdf,.docx', 'f.DOCX', '', true],
      ['a string with a mime wildcard', 'image/*', 'p.png', 'image/png', true],
      ['an exact mime type', 'application/pdf', 'x', 'application/pdf', true],
      ['an array of extensions and mime types', ['.csv', 'text/plain'], 'a.txt', 'text/plain', true],
      ['an object with extensions', { extensions: ['.xlsx'] }, 'a.xlsx', '', true],
      ['an object with mime types', { mimeTypes: ['image/*'] }, 'a.jpg', 'image/jpeg', true],
      ['no restriction', undefined, 'anything.bin', '', true],
      ['a mismatching string', '.pdf', 'a.exe', 'application/x-msdownload', false],
      ['a mismatching mime type', 'image/png', 'a.pdf', 'application/pdf', false],
      ['an unsupported accept value', 42, 'a.pdf', 'application/pdf', false],
    ])('%s', async (_name, accept, fileName, type, accepted) => {
      await open({ accept });
      const input = fileInput(fileName, type);
      c.uploadFile({ target: input } as unknown as Event);
      if (accepted) {
        expect(post.uploadFile).toHaveBeenCalledTimes(1);
        expect(rejected).toEqual([]);
      } else {
        expect(post.uploadFile).not.toHaveBeenCalled();
        expect(rejected).toEqual(['reports.common.docUpload.invalidType']);
      }
    });
  });

  describe('form control', () => {
    it('is required only when marked so', async () => {
      await open({ isRequired: true });
      expect(c.validate()).toEqual({ required: true });
      c.writeValue({ fileName: 'a' } as never);
      expect(c.validate()).toBeNull();
      c.isRequired = false;
      c.writeValue(undefined);
      expect(c.validate()).toBeNull();
    });

    it('registers callbacks and the disabled state', async () => {
      await open();
      const onChange = vi.fn();
      const onTouched = vi.fn();
      c.registerOnChange(onChange);
      c.registerOnTouched(onTouched);
      c.onChange(1);
      c.onTouched();
      expect(onChange).toHaveBeenCalledWith(1);
      expect(onTouched).toHaveBeenCalled();
      c.setDisabledState(true);
      expect(c.disabled).toBe(true);
      c.downloadFile();
      c.removeFile();
      expect(c.removed.observed).toBe(false);
    });

    it('cannot remove when not removable', async () => {
      await open({ removable: false });
      const removed = vi.fn();
      c.removed.subscribe(removed);
      c.data = { fileName: 'x' } as never;
      c.removeFile();
      expect(removed).not.toHaveBeenCalled();
      c.downloadFile();
    });
  });

  describe('inside a reactive form', () => {
    @Component({ template: '<app-doc-upload [formControl]="control" [isRequired]="true" productName="P"></app-doc-upload>', imports: [SharedModule, ReactiveFormsModule] })
    class HostComponent {
      control = new FormControl<unknown>(null);
    }

    it('reports the required error through the validator and takes its value from the control', async () => {
      localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: [REPORTS_PRIVILEGES.fileUploadCreate] }));
      TestBed.configureTestingModule({
        imports: [HostComponent, TranslateModule.forRoot()],
        providers: [{ provide: PostService, useValue: { uploadFile: vi.fn() } }],
      });
      const host = TestBed.createComponent(HostComponent);
      host.detectChanges(false);
      expect(host.componentInstance.control.errors).toEqual({ required: true });
      host.componentInstance.control.setValue({ fileName: 'x' });
      expect(host.componentInstance.control.errors).toBeNull();
      host.componentInstance.control.disable();
      expect(host.nativeElement.querySelector('app-doc-upload')).toBeTruthy();
      host.destroy();
    });
  });
});
