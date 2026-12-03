import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { NEVER, Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../../testing/component-test.utils';
import { ATTACHMENT_MAX_BYTES, MESSAGES_POLL_MS, REACTION_BURST_MS } from '../messages.constants';
import { ChatPartner, Message } from '../messages.models';
import { MessagesService } from '../messages.service';
import { ChatThread } from './chat-thread';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const PARTNER: ChatPartner = { profileId: 'other', fullName: 'Meera Nair', photoId: null, online: true };
const msg = (id: string, from: string, minutesAgo: number, over: Partial<Message> = {}): Message => ({
  id, conversationId: 'c1', senderProfileId: from, content: `text ${id}`, sentAt: new Date(Date.now() - minutesAgo * 60_000).toISOString(),
  readAt: null, deleted: false, ...over,
});
const page = (content: Message[], last = true) => ({ content, last, totalElements: content.length });

describe('ChatThread', () => {
  const service = { messages: vi.fn(), send: vi.fn(), uploadAttachment: vi.fn(), attachment: vi.fn(), markRead: vi.fn(), remove: vi.fn(), react: vi.fn(), removeReaction: vi.fn() };
  const dialog = { confirm: vi.fn() };
  const toast = { error: vi.fn(), success: vi.fn() };
  let fixture: ComponentFixture<ChatThread>;
  let cmp: ChatThread;

  function open(conversationId: string | null = 'c1', partner: ChatPartner = PARTNER): void {
    fixture = createComponent(ChatThread, {
      providers: [
        { provide: MessagesService, useValue: service },
        { provide: RouAppDialogService, useValue: dialog },
        { provide: RouNotificationService, useValue: toast },
      ],
    });
    cmp = fixture.componentInstance;
    fixture.componentRef.setInput('partner', partner);
    fixture.componentRef.setInput('ownProfileId', 'me');
    fixture.componentRef.setInput('conversationId', conversationId);
    refresh(fixture);
    vi.advanceTimersByTime(0);
    refresh(fixture);
  }

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.resetTestingModule();
    for (const m of [...Object.values(service), dialog.confirm, toast.error, toast.success]) m.mockReset();
    service.messages.mockReturnValue(of(page([msg('1', 'other', 120), msg('2', 'me', 60, { readAt: new Date().toISOString() }), msg('3', 'me', 1)])));
    service.markRead.mockReturnValue(of(undefined));
  });
  afterEach(() => vi.useRealTimers());

  const input = () => host(fixture).querySelector('textarea') as HTMLTextAreaElement;
  const type = (text: string) => {
    cmp.form.controls.text.setValue(text);
    refresh(fixture);
  };

  it('shows the partner with their online status and the messages oldest first', () => {
    open();
    expect(textOf(host(fixture).querySelector('.thread__name'))).toBe('Meera Nair');
    expect(host(fixture).querySelector('.thread__status')).not.toBeNull();
    const bubbles = host(fixture).querySelectorAll('.bubble');
    expect(Array.from(bubbles).map((b) => textOf(b.querySelector('.bubble__text')))).toEqual(['text 1', 'text 2', 'text 3']);
    expect(bubbles[0].classList.contains('bubble--mine')).toBe(false);
    expect(bubbles[1].classList.contains('bubble--mine')).toBe(true);
    expect(bubbles[1].querySelector('.bubble__tick--read')).not.toBeNull();
    expect(bubbles[2].querySelector('.bubble__tick--read')).toBeNull();
    expect(bubbles[0].querySelector('.bubble__delete')).toBeNull();
    expect(bubbles[1].querySelector('.bubble__delete')).not.toBeNull();
    expect(cmp.trackMessage(0, cmp.messages[0])).toBe('1');
  });

  it('marks the conversation read when there are unread messages from the other member', () => {
    open();
    expect(service.markRead).toHaveBeenCalledWith('c1');
  });

  it('does not mark anything read when there is nothing unread', () => {
    service.messages.mockReturnValue(of(page([msg('2', 'me', 60)])));
    open();
    expect(service.markRead).not.toHaveBeenCalled();
  });

  it('puts a day separator above the first message of each day, labelled Today', () => {
    service.messages.mockReturnValue(of(page([msg('1', 'other', 3 * 24 * 60), msg('2', 'other', 1)])));
    open();
    const days = host(fixture).querySelectorAll('.day');
    expect(days).toHaveLength(2);
    expect(textOf(days[1])).toBe('Today');
    expect(cmp.startsDay(0)).toBe(true);
    expect(cmp.startsRun(1)).toBe(true);
  });

  it('labels yesterday and older days', () => {
    open();
    expect(cmp.dayLabel(msg('y', 'me', 24 * 60 + 5))).toBe('Yesterday');
    expect(cmp.dayLabel(msg('o', 'me', 10 * 24 * 60))).toMatch(/\d{4}/);
  });

  it('polls for new messages and merges them', () => {
    open();
    service.messages.mockReturnValue(of(page([msg('4', 'other', 0)])));
    vi.advanceTimersByTime(MESSAGES_POLL_MS);
    expect(cmp.messages.map((m) => m.id)).toEqual(['1', '2', '3', '4']);
  });

  it('shows an error when the thread cannot be loaded', () => {
    service.messages.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(cmp.failed).toBe(true);
    expect(host(fixture).querySelector('.thread__state--error')).not.toBeNull();
  });

  it('shows a prompt for the first message when there is no conversation yet', () => {
    open(null);
    expect(service.messages).not.toHaveBeenCalled();
    expect(host(fixture).querySelector('.thread__state--empty')).not.toBeNull();
  });

  it('shows a loading note while the first page is on its way', () => {
    service.messages.mockReturnValue(NEVER);
    open();
    expect(cmp.loading).toBe(true);
    expect(host(fixture).querySelector('.spinner-border')).not.toBeNull();
  });

  it('restarts only for another person or conversation, not for a refreshed partner object', () => {
    open();
    service.messages.mockClear();
    fixture.componentRef.setInput('partner', { ...PARTNER, online: false });
    refresh(fixture);
    vi.advanceTimersByTime(0);
    expect(service.messages).not.toHaveBeenCalled();
    fixture.componentRef.setInput('partner', { ...PARTNER, profileId: 'someone-else' });
    fixture.componentRef.setInput('conversationId', 'c2');
    refresh(fixture);
    vi.advanceTimersByTime(0);
    expect(service.messages).toHaveBeenCalledWith('c2', 0);
    expect(cmp.messages.length).toBeGreaterThan(0);
  });

  it('loads earlier messages', () => {
    service.messages.mockReturnValueOnce(of(page([msg('3', 'me', 1)], false)));
    open();
    expect(host(fixture).querySelector('.thread__earlier')).not.toBeNull();
    service.messages.mockReturnValueOnce(of(page([msg('1', 'other', 500)], true)));
    cmp.loadEarlier();
    expect(service.messages).toHaveBeenLastCalledWith('c1', 1);
    expect(cmp.messages.map((m) => m.id)).toEqual(['1', '3']);
    expect(cmp.hasEarlier).toBe(false);
    service.messages.mockReturnValueOnce(throwError(() => new Error('x')));
    cmp.loadEarlier();
    expect(toast.error).toHaveBeenCalled();
  });

  it('cannot load earlier without a conversation', () => {
    open(null);
    cmp.loadEarlier();
    expect(service.messages).not.toHaveBeenCalled();
  });

  it('sends the typed text, clears the box and reports the conversation id', () => {
    service.send.mockReturnValue(of(msg('5', 'me', 0, { conversationId: 'c1' })));
    open();
    const sent = vi.fn();
    cmp.sent.subscribe(sent);
    expect(cmp.canSend()).toBe(false);
    type('  Hello  ');
    expect(cmp.canSend()).toBe(true);
    cmp.send();
    expect(service.send).toHaveBeenCalledWith({ receiverProfileId: 'other', content: 'Hello', attachmentFileRef: undefined, attachmentFileName: undefined });
    expect(sent).toHaveBeenCalledWith('c1');
    expect(cmp.form.controls.text.value).toBe('');
    expect(cmp.messages.map((m) => m.id)).toContain('5');
  });

  it('sends with Enter but not with Shift+Enter or while composing', () => {
    service.send.mockReturnValue(of(msg('5', 'me', 0)));
    open();
    type('Hi');
    const shift = new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, cancelable: true });
    cmp.onEnter(shift);
    expect(shift.defaultPrevented).toBe(false);
    const composing = new KeyboardEvent('keydown', { key: 'Enter', isComposing: true, cancelable: true });
    cmp.onEnter(composing);
    expect(service.send).not.toHaveBeenCalled();
    const enter = new KeyboardEvent('keydown', { key: 'Enter', cancelable: true });
    cmp.onEnter(enter);
    expect(enter.defaultPrevented).toBe(true);
    expect(service.send).toHaveBeenCalledTimes(1);
  });

  it('shows an error and keeps the text when sending fails', () => {
    service.send.mockReturnValue(throwError(() => new Error('x')));
    open();
    type('Hello');
    cmp.send();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.form.controls.text.value).toBe('Hello');
    expect(cmp.sending).toBe(false);
  });

  it('does not send twice at once', () => {
    const pending = new Subject<Message>();
    service.send.mockReturnValue(pending);
    open();
    type('Hello');
    cmp.send();
    cmp.send();
    expect(service.send).toHaveBeenCalledTimes(1);
    pending.complete();
  });

  it('uploads a chosen attachment first and sends its reference', () => {
    service.uploadAttachment.mockReturnValue(of({ fileRef: 'ref1', fileName: 'cv.pdf', contentType: 'application/pdf', sizeBytes: 10 }));
    service.send.mockReturnValue(of(msg('6', 'me', 0)));
    open();
    const el = document.createElement('input');
    Object.defineProperty(el, 'files', { value: [new File(['x'], 'cv.pdf')] });
    cmp.attach({ target: el } as unknown as Event);
    refresh(fixture);
    expect(textOf(host(fixture).querySelector('.thread__attachment-name'))).toBe('cv.pdf');
    expect(cmp.canSend()).toBe(true);
    cmp.send();
    expect(service.send).toHaveBeenCalledWith({ receiverProfileId: 'other', content: undefined, attachmentFileRef: 'ref1', attachmentFileName: 'cv.pdf' });
    expect(cmp.attachment).toBeNull();
  });

  it('refuses an attachment that is too big and can drop a chosen one', () => {
    open();
    const big = new File(['x'], 'big.bin');
    Object.defineProperty(big, 'size', { value: ATTACHMENT_MAX_BYTES + 1 });
    const el = document.createElement('input');
    Object.defineProperty(el, 'files', { value: [big] });
    cmp.attach({ target: el } as unknown as Event);
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.attachment).toBeNull();
    const ok = document.createElement('input');
    Object.defineProperty(ok, 'files', { value: [new File(['x'], 'a.txt')] });
    cmp.attach({ target: ok } as unknown as Event);
    expect(cmp.attachment).not.toBeNull();
    cmp.clearAttachment();
    expect(cmp.attachment).toBeNull();
    const none = document.createElement('input');
    cmp.attach({ target: none } as unknown as Event);
    expect(cmp.attachment).toBeNull();
  });

  it('deletes a message for everyone after confirming and shows it as deleted', () => {
    service.remove.mockReturnValue(of(msg('2', 'me', 60, { deleted: true, content: null })));
    open();
    dialog.confirm.mockReturnValueOnce(of(false));
    cmp.remove(cmp.messages[1]);
    expect(service.remove).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValueOnce(of(true));
    cmp.remove(cmp.messages[1]);
    refresh(fixture);
    expect(service.remove).toHaveBeenCalledWith('2');
    expect(host(fixture).querySelector('.bubble--deleted')).not.toBeNull();
  });

  it('reports a failed delete', () => {
    service.remove.mockReturnValue(throwError(() => new Error('x')));
    dialog.confirm.mockReturnValue(of(true));
    open();
    cmp.remove(cmp.messages[1]);
    expect(toast.error).toHaveBeenCalled();
  });

  it('downloads an attachment through a temporary link', () => {
    const attachmentMsg = msg('7', 'other', 5, { attachmentFileRef: 'r', attachmentFileName: 'photo.png', attachmentSizeBytes: 2048 });
    service.messages.mockReturnValue(of(page([attachmentMsg])));
    service.attachment.mockReturnValue(of(new Blob(['x'])));
    const create = vi.fn(() => 'blob:x');
    const revoke = vi.fn();
    URL.createObjectURL = create as never;
    URL.revokeObjectURL = revoke as never;
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    open();
    expect(textOf(host(fixture).querySelector('.bubble__file-name'))).toBe('photo.png');
    expect(textOf(host(fixture).querySelector('.bubble__file small'))).toBe('2 KB');
    (host(fixture).querySelector('.bubble__file') as HTMLButtonElement).click();
    expect(service.attachment).toHaveBeenCalledWith('r');
    expect(click).toHaveBeenCalled();
    expect(revoke).toHaveBeenCalledWith('blob:x');
    click.mockRestore();
  });

  it('ignores a download without an attachment and reports a failed one', () => {
    open();
    cmp.download(msg('1', 'me', 1));
    expect(service.attachment).not.toHaveBeenCalled();
    service.attachment.mockReturnValue(throwError(() => new Error('x')));
    cmp.download(msg('1', 'me', 1, { attachmentFileRef: 'r' }));
    expect(toast.error).toHaveBeenCalled();
  });

  it('tracks scrolling to show a jump-to-latest button', () => {
    open();
    const scroller = host(fixture).querySelector('.thread__scroll') as HTMLElement;
    Object.defineProperty(scroller, 'scrollHeight', { value: 2000, configurable: true });
    Object.defineProperty(scroller, 'clientHeight', { value: 400, configurable: true });
    scroller.scrollTop = 0;
    scroller.dispatchEvent(new Event('scroll'));
    refresh(fixture);
    expect(cmp.showJump).toBe(true);
    scroller.scrollTo = vi.fn() as never;
    (host(fixture).querySelector('.thread__jump') as HTMLButtonElement).click();
    expect(cmp.showJump).toBe(false);
    expect(scroller.scrollTo).toHaveBeenCalled();
    scroller.scrollTop = 1600;
    scroller.dispatchEvent(new Event('scroll'));
    expect(cmp.showJump).toBe(false);
  });

  it('grows the text box with what is typed, up to a limit', () => {
    open();
    const area = input();
    Object.defineProperty(area, 'scrollHeight', { value: 500, configurable: true });
    cmp.autosize({ target: area } as unknown as Event);
    expect(area.style.height).toBe('128px');
    Object.defineProperty(area, 'scrollHeight', { value: 40, configurable: true });
    cmp.autosize({ target: area } as unknown as Event);
    expect(area.style.height).toBe('40px');
  });

  it('tells the other member\'s messages from the member\'s own, and closes on back', () => {
    open();
    expect(cmp.isMine(msg('x', 'me', 1))).toBe(true);
    expect(cmp.isMine(msg('x', 'other', 1))).toBe(false);
    const closed = vi.fn();
    cmp.closed.subscribe(closed);
    (host(fixture).querySelector('.thread__back') as HTMLButtonElement).click();
    expect(closed).toHaveBeenCalled();
  });

  describe('emoji', () => {
    const button = () => host(fixture).querySelector('.thread__emoji-btn') as HTMLButtonElement;

    it('opens and closes the emoji panel from its button', () => {
      open();
      expect(host(fixture).querySelector('app-emoji-picker')).toBeNull();

      button().click();
      refresh(fixture);
      expect(cmp.emojiOpen).toBe(true);
      expect(host(fixture).querySelector('app-emoji-picker')).not.toBeNull();
      expect(button().getAttribute('aria-expanded')).toBe('true');

      button().click();
      refresh(fixture);
      expect(cmp.emojiOpen).toBe(false);
    });

    it('closes on Escape and on a click outside the panel, but not on a click inside it', () => {
      open();
      cmp.toggleEmoji();
      refresh(fixture);

      host(fixture).querySelector('.thread__emoji')!.dispatchEvent(new MouseEvent('click', { bubbles: true }));
      expect(cmp.emojiOpen).toBe(true);

      document.body.dispatchEvent(new MouseEvent('click', { bubbles: true }));
      expect(cmp.emojiOpen).toBe(false);

      cmp.toggleEmoji();
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      expect(cmp.emojiOpen).toBe(false);
    });

    it('puts a chosen emoji into the box at the caret and leaves the panel open', () => {
      open();
      cmp.toggleEmoji();
      type('hello world');
      input().setSelectionRange(5, 5);

      cmp.insertEmoji('😊');
      vi.advanceTimersByTime(0);

      expect(cmp.form.controls.text.value).toBe('hello😊 world');
      expect(input().selectionStart).toBe(7);
      expect(cmp.emojiOpen).toBe(true);
    });

    it('replaces the selected text with the emoji', () => {
      open();
      type('hello world');
      input().setSelectionRange(6, 11);

      cmp.insertEmoji('🌍');

      expect(cmp.form.controls.text.value).toBe('hello 🌍');
    });

    it('does not insert an emoji that would make the message too long', () => {
      open();
      type('x'.repeat(cmp.maxLength));

      cmp.insertEmoji('😀');

      expect(cmp.form.controls.text.value).toBe('x'.repeat(cmp.maxLength));
    });

    it('lets an emoji-only message be sent like any other text', () => {
      service.send.mockReturnValue(of(msg('9', 'me', 0, { content: '😊' })));
      open();
      cmp.insertEmoji('😊');

      expect(cmp.canSend()).toBe(true);
      cmp.send();

      expect(service.send).toHaveBeenCalledWith(expect.objectContaining({ content: '😊' }));
    });

    it('draws a message that is only a few emoji large, and ordinary text, files and deleted messages normally', () => {
      service.messages.mockReturnValue(of(page([
        msg('1', 'other', 10, { content: '😊' }),
        msg('2', 'me', 9, { content: '👍🏽 🇮🇳' }),
        msg('3', 'other', 8, { content: 'hi 😊' }),
        msg('4', 'me', 7, { content: '😊', attachmentFileRef: 'f1', attachmentFileName: 'a.png' }),
        msg('5', 'me', 6, { content: '😊', deleted: true }),
        msg('6', 'other', 5, { content: '😊😊😊😊' }),
      ])));
      open();

      const big = Array.from(host(fixture).querySelectorAll('.bubble')).map((b) => b.classList.contains('bubble--emoji'));

      expect(big).toEqual([true, true, false, false, false, false]);
    });
  });

  describe('reactions', () => {
    const chips = (index = 0) => Array.from(host(fixture).querySelectorAll('.bubble')[index].querySelectorAll('.bubble__chip')) as HTMLElement[];

    it('shows the reactions under a message, the member\'s own marked', () => {
      service.messages.mockReturnValue(of(page([msg('1', 'other', 10, { senderReaction: '😮', recipientReaction: '👍' })])));
      open();

      expect(chips().map((c) => c.textContent?.trim())).toEqual(['👍', '😮']);
      expect(chips()[0].classList.contains('bubble__chip--mine')).toBe(true);
      expect(chips()[1].classList.contains('bubble__chip--mine')).toBe(false);
    });

    it('offers the quick reactions on a message and closes the bar on Escape and on an outside click', () => {
      open();
      const first = host(fixture).querySelector('.bubble') as HTMLElement;

      (first.querySelector('.bubble__react-btn') as HTMLButtonElement).click();
      refresh(fixture);
      expect(first.querySelectorAll('.bubble__react-bar .bubble__react-emoji').length).toBe(cmp.quickReactions.length + 1);

      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      refresh(fixture);
      expect(cmp.reactingTo).toBeNull();

      cmp.toggleReactions(cmp.messages[0]);
      document.body.dispatchEvent(new MouseEvent('click', { bubbles: true }));
      expect(cmp.reactingTo).toBeNull();
    });

    it('opens the whole emoji panel from the plus', () => {
      open();
      cmp.toggleReactions(cmp.messages[0]);
      refresh(fixture);

      (host(fixture).querySelector('.bubble__react-more') as HTMLButtonElement).click();
      refresh(fixture);

      expect(cmp.reactionPanelOpen).toBe(true);
      expect(host(fixture).querySelector('.bubble__react-pop app-emoji-picker')).not.toBeNull();
    });

    it('does not offer reactions on a deleted message', () => {
      service.messages.mockReturnValue(of(page([msg('1', 'other', 10, { deleted: true, content: null })])));
      open();

      expect(host(fixture).querySelector('.bubble__react-btn')).toBeNull();
    });

    it('shows a reaction at once and replaces it with the answer of the server', () => {
      const answer = msg('1', 'other', 10, { recipientReaction: '👍', readAt: '2026-10-24T11:00:00Z' });
      service.messages.mockReturnValue(of(page([msg('1', 'other', 10)])));
      service.react.mockReturnValue(of(answer));
      open();

      cmp.react(cmp.messages[0], '👍');

      expect(service.react).toHaveBeenCalledWith('1', '👍');
      expect(cmp.messages[0]).toBe(answer);
      expect(cmp.reactingTo).toBeNull();
    });

    it('takes the reaction back when the same emoji is chosen again', () => {
      service.messages.mockReturnValue(of(page([msg('1', 'other', 10, { recipientReaction: '👍' })])));
      service.removeReaction.mockReturnValue(of(msg('1', 'other', 10, { recipientReaction: null })));
      open();

      cmp.react(cmp.messages[0], '👍');

      expect(service.removeReaction).toHaveBeenCalledWith('1');
      expect(service.react).not.toHaveBeenCalled();
      expect(cmp.messages[0].recipientReaction).toBeNull();
    });

    it('replaces my reaction when another emoji is chosen and keeps the other member\'s', () => {
      service.messages.mockReturnValue(of(page([msg('1', 'other', 10, { senderReaction: '😮', recipientReaction: '👍' })])));
      service.react.mockReturnValue(of(msg('1', 'other', 10, { senderReaction: '😮', recipientReaction: '🙏' })));
      open();

      cmp.react(cmp.messages[0], '🙏');

      expect(service.react).toHaveBeenCalledWith('1', '🙏');
      expect(cmp.messages[0]).toMatchObject({ senderReaction: '😮', recipientReaction: '🙏' });
    });

    it('puts the message back and says so when the reaction is refused', () => {
      service.messages.mockReturnValue(of(page([msg('1', 'other', 10, { senderReaction: '😮' })])));
      service.react.mockReturnValue(throwError(() => new Error('refused')));
      open();

      cmp.react(cmp.messages[0], '👍');

      expect(cmp.messages[0].recipientReaction).toBeUndefined();
      expect(cmp.messages[0].senderReaction).toBe('😮');
      expect(toast.error).toHaveBeenCalledWith('Could not save your reaction. Try again.');
    });

    describe('animation', () => {
      const burst = () => host(fixture).querySelector('.bubble__burst') as HTMLElement | null;

      it('plays the chosen emoji\'s own animation over the message, then removes it', () => {
        service.messages.mockReturnValue(of(page([msg('1', 'other', 10)])));
        service.react.mockReturnValue(of(msg('1', 'other', 10, { recipientReaction: '❤️' })));
        open();

        cmp.react(cmp.messages[0], '❤️');
        refresh(fixture);

        expect(cmp.burst).toEqual({ messageId: '1', emoji: '❤️', effect: 'beat' });
        expect(burst()?.classList.contains('burst--beat')).toBe(true);
        expect(burst()?.querySelectorAll('.bubble__burst-emoji')).toHaveLength(cmp.burstParticles.length);
        expect(burst()?.textContent).toContain('❤️');
        expect(host(fixture).querySelector('.bubble__chip--fresh')).not.toBeNull();

        vi.advanceTimersByTime(REACTION_BURST_MS);
        refresh(fixture);

        expect(cmp.burst).toBeNull();
        expect(burst()).toBeNull();
        expect(host(fixture).querySelector('.bubble__chip--fresh')).toBeNull();
      });

      it('uses a pop for an emoji that has no animation of its own', () => {
        service.messages.mockReturnValue(of(page([msg('1', 'other', 10)])));
        service.react.mockReturnValue(of(msg('1', 'other', 10, { recipientReaction: '🎉' })));
        open();

        cmp.react(cmp.messages[0], '🎉');

        expect(cmp.burst?.effect).toBe('pop');
      });

      it('does not animate when a reaction is taken back', () => {
        service.messages.mockReturnValue(of(page([msg('1', 'other', 10, { recipientReaction: '👍' })])));
        service.removeReaction.mockReturnValue(of(msg('1', 'other', 10)));
        open();

        cmp.react(cmp.messages[0], '👍');

        expect(cmp.burst).toBeNull();
      });

      it('restarts the animation for a new choice before the last one has ended', () => {
        service.messages.mockReturnValue(of(page([msg('1', 'other', 10)])));
        service.react.mockImplementation((_id: string, emoji: string) => of(msg('1', 'other', 10, { recipientReaction: emoji })));
        open();

        cmp.react(cmp.messages[0], '😂');
        vi.advanceTimersByTime(REACTION_BURST_MS - 100);
        cmp.react(cmp.messages[0], '😮');

        expect(cmp.burst).toEqual({ messageId: '1', emoji: '😮', effect: 'zoom' });
        vi.advanceTimersByTime(REACTION_BURST_MS - 100);
        expect(cmp.burst).not.toBeNull();
        vi.advanceTimersByTime(200);
        expect(cmp.burst).toBeNull();
      });

      it('stops the timer when the thread is closed', () => {
        service.messages.mockReturnValue(of(page([msg('1', 'other', 10)])));
        service.react.mockReturnValue(of(msg('1', 'other', 10, { recipientReaction: '🙏' })));
        open();

        cmp.react(cmp.messages[0], '🙏');
        fixture.destroy();

        expect(() => vi.advanceTimersByTime(REACTION_BURST_MS)).not.toThrow();
      });
    });

    it('keeps the reaction button clear of the delete button on my own messages', () => {
      service.messages.mockReturnValue(of(page([msg('1', 'me', 10)])));
      open();

      const bubble = host(fixture).querySelector('.bubble--mine') as HTMLElement;

      expect(bubble.querySelector('.bubble__react-btn')).not.toBeNull();
      expect(bubble.querySelector('.bubble__delete')).not.toBeNull();
    });

    it('lets a chip be tapped to react the same way, and tracks chips by emoji', () => {
      service.messages.mockReturnValue(of(page([msg('1', 'other', 10, { senderReaction: '😂' })])));
      service.react.mockReturnValue(of(msg('1', 'other', 10, { senderReaction: '😂', recipientReaction: '😂' })));
      open();

      chips()[0].click();

      expect(service.react).toHaveBeenCalledWith('1', '😂');
      expect(cmp.trackChip(0, { emoji: '😂', count: 1, mine: false })).toBe('😂');
    });
  });
});