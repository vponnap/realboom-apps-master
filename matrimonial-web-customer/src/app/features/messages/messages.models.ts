/** matrimonial-api ConversationResponse. */
export interface Conversation {
  id: string;
  otherProfileId: string;
  otherProfileFullName: string;
  otherProfilePhotoId?: string | null;
  lastMessagePreview?: string | null;
  lastMessageAt?: string | null;
  createdAt: string;
  otherProfileOnline: boolean;
}

/** matrimonial-api MessageResponse. */
export interface Message {
  id: string;
  conversationId: string;
  senderProfileId: string;
  content?: string | null;
  attachmentFileRef?: string | null;
  attachmentContentType?: string | null;
  attachmentFileName?: string | null;
  attachmentSizeBytes?: number | null;
  sentAt: string;
  readAt?: string | null;
  /** The sender deleted it for everyone; the content is blank. */
  deleted: boolean;
  /** The emoji the message's sender and the other member reacted with (one each); null or missing = none. */
  senderReaction?: string | null;
  recipientReaction?: string | null;
}

/** A reaction shown under a message: the emoji, how many members used it, and whether the signed-in member is one of them. */
export interface ReactionChip {
  emoji: string;
  count: number;
  mine: boolean;
}

/** What a send carries: text, an uploaded attachment, or both. */
export interface SendMessageInput {
  receiverProfileId: string;
  content?: string;
  attachmentFileRef?: string;
  attachmentFileName?: string;
}

/** Answer to an attachment upload. */
export interface MessageAttachment {
  fileRef: string;
  contentType: string;
  fileName: string;
  sizeBytes: number;
}

/** Who a thread is with, whether or not a conversation exists yet. */
export interface ChatPartner {
  profileId: string;
  fullName: string;
  photoId: string | null;
  /** From the conversation list; unknown (undefined) before a first message. */
  online?: boolean;
}
