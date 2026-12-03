import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Paged } from '../../core/models/paged.models';
import { ApiService } from '../../core/services/api.service';
import { CONVERSATIONS_PAGE_SIZE, MESSAGES_PAGE_SIZE } from './messages.constants';
import { Conversation, Message, MessageAttachment, SendMessageInput } from './messages.models';

/** Conversations and messages between matched members. */
@Injectable({ providedIn: 'root' })
export class MessagesService {
  private readonly api = inject(ApiService);

  conversations(): Observable<Paged<Conversation>> {
    return this.api.get<Paged<Conversation>>('/conversations', { page: 0, size: CONVERSATIONS_PAGE_SIZE });
  }

  /** One page of a thread, page 0 being the newest messages. */
  messages(conversationId: string, page: number): Observable<Paged<Message>> {
    return this.api.get<Paged<Message>>(`/conversations/${encodeURIComponent(conversationId)}/messages`, { page, size: MESSAGES_PAGE_SIZE });
  }

  send(input: SendMessageInput): Observable<Message> {
    return this.api.post<Message>('/messages', input);
  }

  /** Stores the file and returns the reference to hand back on {@link send}. */
  uploadAttachment(file: File): Observable<MessageAttachment> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.api.post<MessageAttachment>('/messages/attachments', form);
  }

  /** An attachment's bytes (fetched with the member's token, then saved by the browser). */
  attachment(fileRef: string): Observable<Blob> {
    return this.api.getBlob(`/messages/attachments/${encodeURIComponent(fileRef)}`);
  }

  markRead(conversationId: string): Observable<void> {
    return this.api.post<void>(`/conversations/${encodeURIComponent(conversationId)}/read`);
  }

  /** Sets the member's emoji reaction on a message (replacing an earlier one). */
  react(messageId: string, emoji: string): Observable<Message> {
    return this.api.put<Message>(`/messages/${encodeURIComponent(messageId)}/reaction`, { emoji });
  }

  /** Removes the member's reaction on a message. */
  removeReaction(messageId: string): Observable<Message> {
    return this.api.delete<Message>(`/messages/${encodeURIComponent(messageId)}/reaction`);
  }

  /** Sender-only "delete for everyone": the content is blanked and the message flagged deleted. */
  remove(messageId: string): Observable<Message> {
    return this.api.delete<Message>(`/messages/${encodeURIComponent(messageId)}`);
  }
}
