/** One in-app notification (Rider_NMS InAppNotification). */
export interface AppNotification {
  id: string;
  userId?: string;
  title: string;
  message: string;
  read: boolean;
  createdAt: string;
}

/** Answer of the unread counter. */
export interface UnreadCount {
  unreadCount: number;
}
