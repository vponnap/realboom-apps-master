import { Component, ElementRef, ViewChild, AfterViewChecked, Input, EventEmitter, Output, SimpleChanges, OnChanges, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Subscription } from 'rxjs';
import { hostUserEmail } from '../utils/host-user.util';
import { NotificationService } from '../service/notification.service';
import { ChatContext, ChatMessage, SuggestionItem } from '../model';
@Component({
  selector: 'app-chat',
  standalone: false,
  templateUrl: './chat.component.html',
  styleUrls: ['./chat.component.scss']
})
export class ChatComponent implements OnInit, OnDestroy, AfterViewChecked, OnChanges {
  @Input() context: ChatContext | null = null;
  @Input() isOpen!: boolean;
  @Output() closed = new EventEmitter<void>();
  @Output() send = new EventEmitter<{ text: string; context: ChatContext | null; messageId: string; }>();                                            // ✅ parent handles API call
  @Input() prefillMessage: string | null = null;
  message = '';
  messages: ChatMessage[] = [];
  typing = false;
  editingMessageId!: any;
  editText!: any
  hoveredId!: any
  @ViewChild('scrollContainer') private scrollContainer!: ElementRef;
  private chatSubscription?: Subscription;
  private readonly translate = inject(TranslateService);
  user!: any;
  userInitial!: any
  constructor(private notificationService: NotificationService) {
  }
  ngOnInit() {
    this.user = hostUserEmail();
    this.chatSubscription = this.notificationService.chatResponse$
      .subscribe(response => {
        if (response) {
          this.stopBotTyping();
          this.streamBotResponse(response.text);
          this.handleIncomingMessage(response);
        }
      });
    this.setUserInitial();
  }
  ngOnDestroy() {
    this.chatSubscription?.unsubscribe();
  }
  private setUserInitial() {
    if (this.user && this.user.length > 0) {
      this.userInitial = this.user.charAt(0).toUpperCase();
    }
  }
  toggleChat() {
    // this.isOpen = !this.isOpen;
    // Scroll when opening chat
    if (this.isOpen) {
      this.closed.emit();
    }
    setTimeout(() => this.scrollToBottom(), 0);
  }
  ngOnChanges(changes: SimpleChanges) {
    if (changes['prefillMessage'] && this.prefillMessage) {
      this.isOpen = true;
      const hasExistingBanner = this.messages.some(
        (msg) => msg.sender === 'bot' && msg.text === this.prefillMessage
      );
      if (!hasExistingBanner) {
        this.messages.push({
          id: this.generateId(),
          text: this.prefillMessage,
          sender: 'bot',
          type: 'SUGGESTIONS',
          suggestions: [
            {
              label: this.translate.instant('reports.common.chat.analyzeFile'),
              selected: false,
              action: 'analyze',
              questionIndex:null,
            }
          ],
          timestamp: new Date()
        });
      }
      this.message = '';
      setTimeout(() => this.scrollToBottom(), 0);
      this.sendMessage();
    }
  }
  sendMessage() {
    if (!this.message.trim()) return;
    const userText = this.message;
    const userMessage: ChatMessage = {
      id: this.generateId(),
      text: this.message,
      sender: this.user,
      timestamp: new Date()
    };
    this.messages.push(userMessage);
    this.message = '';
    // Force scroll after user sends message
    setTimeout(() => this.scrollToBottom(), 0);
    this.startBotTyping();
    // setTimeout(() => {
    //   this.streamBotResponse(
    //     "Hello 👋 I am Reports Assistant. This is a streaming AI-style response for your enterprise system."
    //   );
    // }, 1000);
    this.notificationService.sendMessageToBackend(userText);
  }
  generateId(): string {
    return 'msg-' + Date.now() + '-' + Math.random().toString(36).substring(2);
  }
  onEnter(event: KeyboardEvent) {
    if (event.key === 'Enter') {
      this.sendMessage();
    }
  }
  private startBotTyping() {
    this.typing = true;
  }
  private stopBotTyping() {
    this.typing = false;
  }
  private streamBotResponse(fullText: string) {
    this.stopBotTyping();
    let currentText = '';
    const words = fullText.split(' ');
    const interval = 80;
    const botMessage: ChatMessage = {
      id: this.generateId(),
      text: '',
      sender: 'bot',
      timestamp: new Date()
    };
    this.messages.push(botMessage);
    let index = 0;
    const streaming = setInterval(() => {
      if (index < words.length) {
        currentText += words[index] + ' ';
        botMessage.text = currentText;
        // Keep scrolling during streaming
        setTimeout(() => this.scrollToBottom(), 0);
        index++;
      } else {
        clearInterval(streaming);
      }
    }, interval);
  }
  private isUserNearBottom(): boolean {
    if (!this.scrollContainer) return true;
    const threshold = 120;
    const element = this.scrollContainer.nativeElement;
    const position = element.scrollTop + element.offsetHeight;
    const height = element.scrollHeight;
    return position > height - threshold;
  }
  ngAfterViewChecked() {
    if (this.scrollContainer && this.isUserNearBottom()) {
      this.scrollToBottom();
    }
  }
  private scrollToBottom() {
    try {
      const element = this.scrollContainer?.nativeElement;
      if (!element) return;
      element.scroll({
        top: element.scrollHeight,
        behavior: 'smooth'   //Smooth professional scrolling
      });
    } catch { }
  }
  updateMessage(id: string, newText: string) {
    this.messages = this.messages.map(msg =>
      msg.id === id
        ? {
          ...msg,
          text: newText,
          edited: true,            // mark as edited
          timestamp: new Date()    // optional
        }
        : msg
    );
  }
  onEditMessage(messageId: string, updatedText: string) {
    this.updateMessage(messageId, updatedText);
  }
  cancelEdit() {
    this.editingMessageId = null;
  }
  enableEdit(msg: ChatMessage) {
    this.editingMessageId = msg.id;
    this.editText = msg.text;
  }
  saveEdit(id: string) {
    this.messages = this.messages.map(m =>
      m.id === id
        ? { ...m, text: this.editText, edited: true, timestamp: new Date() }
        : m
    );
    this.editingMessageId = null;
  }
  autoResize(textarea: HTMLTextAreaElement) {
    textarea.style.height = 'auto';
    textarea.style.height = textarea.scrollHeight + 'px';
  }
  selectSuggestion(msg: ChatMessage, suggestion: SuggestionItem) {
    if (suggestion.selected) return;
    suggestion.selected = true;
    const userText = suggestion.label;
    const userMessage: ChatMessage = {
      id: this.generateId(),
      text: userText,
      sender: this.user,
      timestamp: new Date()
    };
    this.messages.push(userMessage);
    setTimeout(() => this.scrollToBottom(), 0);
    this.startBotTyping();
    this.notificationService.sendMessageToBackend(userText);
  }
  handleIncomingMessage(response: any) {
    if (response.type === 'SUGGESTIONS') {
      const suggestionItems = response.suggestions.map((q: string) => ({
        label: q,
        selected: false
      }));
      this.messages.push({
        id: this.generateId(),
        text: response.message || '',   // safe fallback
        sender: 'bot',
        type: 'SUGGESTIONS',
        suggestions: suggestionItems,
        timestamp: new Date()
      });
    } else if (response.message && response.message.trim() !== '') {
      this.messages.push({
        id: this.generateId(),
        text: response.message,
        sender: 'bot',
        type: 'TEXT',
        timestamp: new Date()
      });
    }
    setTimeout(() => this.scrollToBottom(), 0);
  }
  @ViewChild('editor') editor!: ElementRef;
  @ViewChild('fileInput') fileInput!: ElementRef;
  onInput() {
    this.message = this.editor.nativeElement.innerText;
  }
  handleKeyDown(event: KeyboardEvent) {
    // send on enter
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendMessage();
      this.message = '';
      this.editor.nativeElement.innerHTML = '';
    }
    // bold shortcut
    if (event.ctrlKey && event.key === 'b') {
      event.preventDefault();
      document.execCommand('bold');
    }
    // italic
    if (event.ctrlKey && event.key === 'i') {
      event.preventDefault();
      document.execCommand('italic');
    }
  }
  handleFiles(event: any) {
    const files = event.target.files;
    console.log("Files:", files);
  }
}
