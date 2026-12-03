import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { BehaviorSubject } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { ChatMessage } from '../model';
import { NotificationService } from '../service/notification.service';
import { SharedModule } from '../shared.module';
import { ChatComponent } from './chat.component';

type Spy = ReturnType<typeof vi.fn>;

describe('ChatComponent', () => {
  let fixture: ComponentFixture<ChatComponent>;
  let c: ChatComponent;
  let responses: BehaviorSubject<unknown>;
  let notification: { chatResponse$: unknown; sendMessageToBackend: Spy };
  const root = () => fixture.nativeElement as HTMLElement;

  async function open(isOpen = true, withUser = true): Promise<void> {
    if (withUser) localStorage.setItem('user_data', JSON.stringify({ email: 'alice@example.com' }));
    responses = new BehaviorSubject<unknown>(null);
    notification = { chatResponse$: responses.asObservable(), sendMessageToBackend: vi.fn() };
    TestBed.configureTestingModule({
      imports: [SharedModule, TranslateModule.forRoot()],
      providers: [{ provide: NotificationService, useValue: notification }],
    });
    fixture = TestBed.createComponent(ChatComponent);
    c = fixture.componentInstance;
    c.isOpen = isOpen;
    fixture.detectChanges(false);
    await fixture.whenStable();
  }

  afterEach(() => {
    vi.useRealTimers();
    fixture?.destroy();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('renders nothing while closed and the panel when open', async () => {
    await open(false);
    expect(root().querySelector('.chat-popup')).toBeNull();
    c.isOpen = true;
    await refresh(fixture);
    expect(root().querySelector('.chat-popup')).toBeTruthy();
    expect(root().querySelector('.title')?.textContent).toContain('assistantTitle');
  });

  it('knows the signed-in user and shows their initial on their messages', async () => {
    await open();
    expect(c.user).toBe('alice@example.com');
    expect(c.userInitial).toBe('A');
    c.message = 'hello';
    c.sendMessage();
    await refresh(fixture);
    expect(notification.sendMessageToBackend).toHaveBeenCalledWith('hello');
    expect(c.messages.length).toBe(1);
    expect(c.messages[0].sender).toBe('alice@example.com');
    expect(c.message).toBe('');
    expect(c.typing).toBe(true);
    expect(root().querySelector('.user-avatar')?.textContent?.trim()).toBe('A');
    expect(root().querySelector('.typing-bubble')).toBeTruthy();
  });

  it('does not send an empty message', async () => {
    await open();
    c.message = '   ';
    c.sendMessage();
    expect(c.messages).toEqual([]);
    expect(notification.sendMessageToBackend).not.toHaveBeenCalled();
  });

  it('works without a stored user', async () => {
    await open(true, false);
    expect(c.user).toBe('');
    expect(c.userInitial).toBeUndefined();
  });

  it('sends with the send button and with Enter in the editor, but not Shift+Enter', async () => {
    await open();
    const editor = root().querySelector<HTMLElement>('.editor-box')!;
    editor.innerText = 'via enter';
    editor.dispatchEvent(new Event('input'));
    expect(c.message).toBe('via enter');
    editor.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, cancelable: true }));
    expect(c.messages.length).toBe(0);
    editor.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', cancelable: true }));
    expect(notification.sendMessageToBackend).toHaveBeenCalledWith('via enter');
    expect(editor.innerHTML).toBe('');
    c.message = 'via button';
    root().querySelector<HTMLButtonElement>('.send-btn')!.click();
    expect(notification.sendMessageToBackend).toHaveBeenLastCalledWith('via button');
    c.message = 'plain';
    c.onEnter({ key: 'Enter' } as KeyboardEvent);
    c.onEnter({ key: 'a' } as KeyboardEvent);
    expect(notification.sendMessageToBackend).toHaveBeenLastCalledWith('plain');
  });

  it('handles the bold and italic shortcuts', async () => {
    await open();
    const exec = vi.fn();
    (document as unknown as { execCommand: Spy }).execCommand = exec;
    const editor = root().querySelector<HTMLElement>('.editor-box')!;
    editor.dispatchEvent(new KeyboardEvent('keydown', { key: 'b', ctrlKey: true, cancelable: true }));
    editor.dispatchEvent(new KeyboardEvent('keydown', { key: 'i', ctrlKey: true, cancelable: true }));
    expect(exec).toHaveBeenNthCalledWith(1, 'bold');
    expect(exec).toHaveBeenNthCalledWith(2, 'italic');
  });

  it('closes from the header button when open', async () => {
    await open();
    const closed = vi.fn();
    c.closed.subscribe(closed);
    root().querySelector<HTMLButtonElement>('.close-btn')!.click();
    expect(closed).toHaveBeenCalledTimes(1);
    c.isOpen = false;
    c.toggleChat();
    expect(closed).toHaveBeenCalledTimes(1);
  });

  describe('prefilled row question', () => {
    it('adds one suggestion banner and sends it, once per distinct prefill', async () => {
      await open();
      c.prefillMessage = 'Explain this row';
      c.ngOnChanges({ prefillMessage: { currentValue: 'Explain this row', previousValue: null, firstChange: true, isFirstChange: () => true } });
      expect(c.isOpen).toBe(true);
      expect(c.messages[0].type).toBe('SUGGESTIONS');
      expect(c.messages[0].suggestions?.[0].action).toBe('analyze');
      const first = c.messages.length;
      c.ngOnChanges({ prefillMessage: { currentValue: 'Explain this row', previousValue: null, firstChange: false, isFirstChange: () => false } });
      expect(c.messages.filter((m) => m.type === 'SUGGESTIONS').length).toBe(1);
      expect(c.messages.length).toBeGreaterThanOrEqual(first);
      c.ngOnChanges({});
    });

    it('selecting a suggestion sends it once', async () => {
      await open();
      const msg: ChatMessage = { id: '1', text: 't', sender: 'bot', timestamp: new Date(), type: 'SUGGESTIONS', suggestions: [{ label: 'Analyze', selected: false, questionIndex: null }] };
      c.messages = [msg];
      await refresh(fixture);
      root().querySelector<HTMLButtonElement>('.suggestions button')!.click();
      expect(notification.sendMessageToBackend).toHaveBeenCalledWith('Analyze');
      expect(msg.suggestions![0].selected).toBe(true);
      c.selectSuggestion(msg, msg.suggestions![0]);
      expect(notification.sendMessageToBackend).toHaveBeenCalledTimes(1);
      expect(c.typing).toBe(true);
    });
  });

  describe('assistant answers', () => {
    it('streams a text answer word by word and stops typing', async () => {
      vi.useFakeTimers();
      await open();
      c.typing = true;
      responses.next({ text: 'one two three', message: 'one two three' });
      expect(c.typing).toBe(false);
      const streaming = c.messages[0];
      vi.advanceTimersByTime(80 * 4);
      expect(streaming.text.trim()).toBe('one two three');
      expect(c.messages[1].type).toBe('TEXT');
      expect(c.messages[1].sender).toBe('bot');
    });

    it('turns a suggestion answer into selectable questions', async () => {
      await open();
      c.handleIncomingMessage({ type: 'SUGGESTIONS', message: 'Pick one', suggestions: ['Q1', 'Q2'] });
      const bubble = c.messages[0];
      expect(bubble.suggestions?.map((s) => s.label)).toEqual(['Q1', 'Q2']);
      c.handleIncomingMessage({ type: 'SUGGESTIONS', suggestions: [] });
      expect(c.messages[1].text).toBe('');
      c.handleIncomingMessage({ message: '   ' });
      expect(c.messages.length).toBe(2);
    });
  });

  describe('editing', () => {
    it('edits the text of a message and marks it edited', async () => {
      await open();
      c.messages = [{ id: 'm1', text: 'old', sender: 'user', timestamp: new Date() }];
      c.user = 'user';
      c.hoveredId = 'm1';
      await refresh(fixture);
      root().querySelector<HTMLButtonElement>('.edit-icon')!.click();
      expect(c.editingMessageId).toBe('m1');
      expect(c.editText).toBe('old');
      await refresh(fixture);
      expect(root().querySelector('.edit-container')).toBeTruthy();
      c.editText = 'new';
      root().querySelector<HTMLButtonElement>('.edit-btn.save')!.click();
      expect(c.messages[0].text).toBe('new');
      expect(c.messages[0].edited).toBe(true);
      expect(c.editingMessageId).toBeNull();
      await refresh(fixture);
      expect(root().textContent).toContain('edited');
    });

    it('cancels an edit and updates through the helpers', async () => {
      await open();
      c.messages = [{ id: 'm1', text: 'old', sender: 'user', timestamp: new Date() }];
      c.enableEdit(c.messages[0]);
      c.cancelEdit();
      expect(c.editingMessageId).toBeNull();
      c.onEditMessage('m1', 'changed');
      expect(c.messages[0].text).toBe('changed');
      c.updateMessage('other', 'ignored');
      expect(c.messages[0].text).toBe('changed');
    });

    it('resizes the edit box to its content', async () => {
      await open();
      const area = document.createElement('textarea');
      Object.defineProperty(area, 'scrollHeight', { value: 80 });
      c.autoResize(area);
      expect(area.style.height).toBe('80px');
    });
  });

  describe('misc', () => {
    it('generates distinct ids and logs picked files', async () => {
      await open();
      expect(c.generateId()).not.toBe(c.generateId());
      const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
      c.handleFiles({ target: { files: ['f'] } });
      expect(log).toHaveBeenCalledWith('Files:', ['f']);
    });

    it('scrolls the body to the bottom when the user is near it', async () => {
      await open();
      await refresh(fixture);
      const body = root().querySelector<HTMLElement>('.chat-body')!;
      const scroll = vi.fn();
      Object.defineProperty(body, 'scroll', { value: scroll });
      Object.defineProperty(body, 'scrollHeight', { value: 500, configurable: true });
      Object.defineProperty(body, 'offsetHeight', { value: 400, configurable: true });
      body.scrollTop = 90;
      c.ngAfterViewChecked();
      expect(scroll).toHaveBeenCalledWith({ top: 500, behavior: 'smooth' });
      scroll.mockClear();
      Object.defineProperty(body, 'scrollHeight', { value: 5000, configurable: true });
      c.ngAfterViewChecked();
      expect(scroll).not.toHaveBeenCalled();
    });

    it('stops listening for answers when destroyed', async () => {
      await open();
      expect(responses.observed).toBe(true);
      fixture.destroy();
      expect(responses.observed).toBe(false);
    });
  });
});
