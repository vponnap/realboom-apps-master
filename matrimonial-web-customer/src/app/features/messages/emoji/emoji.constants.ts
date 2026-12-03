/**
 * The emoji the message box offers. A small, curated set is bundled with the app on purpose: it needs no network (a picker
 * that fetches its data from a CDN would break the site's content security policy and tell a third party what members type),
 * adds nothing to the build, and covers what is used in chat.
 */

export interface EmojiCategory {
  key: string;
  /** i18n key of the category's name (customerApp.messages.emoji.categories.*). */
  labelKey: string;
  /** The emoji shown on the category's tab. */
  icon: string;
  emojis: readonly string[];
}

export const EMOJI_CATEGORIES: readonly EmojiCategory[] = [
  {
    key: 'smileys', labelKey: 'customerApp.messages.emoji.categories.smileys', icon: '😀',
    emojis: ['😀', '😃', '😄', '😁', '😆', '😅', '😂', '🤣', '🙂', '😉', '😊', '😇', '🥰', '😍', '🤩', '😘', '😗', '😚', '😋', '😛', '😜', '🤪', '😝', '🤗', '🤭', '🤔', '🤐', '😐', '😑', '😶', '😏', '😒', '🙄', '😬', '😌', '😔', '😪', '😴', '😷', '🤒', '🤕', '🥵', '🥶', '😵', '🤯', '🥳', '😎', '🤓', '😕', '😟', '🙁', '😮', '😲', '😳', '🥺', '😢', '😭', '😱', '😖', '😞', '😓', '😩', '😫', '😤', '😡', '🤬'],
  },
  {
    key: 'gestures', labelKey: 'customerApp.messages.emoji.categories.gestures', icon: '👍',
    emojis: ['👍', '👎', '👌', '✌️', '🤞', '🤟', '🤘', '🤙', '👈', '👉', '👆', '👇', '☝️', '✋', '🤚', '🖐️', '🖖', '👋', '🤝', '🙏', '👏', '🙌', '👐', '🤲', '💪', '🙇', '🤷', '🤦', '💁', '🙋', '🙆', '🙅', '🤳', '✍️', '💅'],
  },
  {
    key: 'hearts', labelKey: 'customerApp.messages.emoji.categories.hearts', icon: '❤️',
    emojis: ['❤️', '🧡', '💛', '💚', '💙', '💜', '🖤', '🤍', '🤎', '💔', '❣️', '💕', '💞', '💓', '💗', '💖', '💘', '💝', '💟', '💌', '😻', '💑', '💏', '👩‍❤️‍👨', '💍', '👰', '🤵', '🌹', '🌷', '🌸', '💐', '🥂', '🍾'],
  },
  {
    key: 'celebrate', labelKey: 'customerApp.messages.emoji.categories.celebrate', icon: '🎉',
    emojis: ['🎉', '🎊', '🎈', '🎁', '🎂', '🍰', '🪔', '🎆', '🎇', '✨', '🌟', '⭐', '💫', '🔥', '💯', '🏆', '🥇', '🎶', '🎵', '🎤', '💃', '🕺', '🪭', '🛕', '🕉️', '📿', '🪷', '🌺', '🌼', '🎀', '🧿', '🥳'],
  },
  {
    key: 'nature', labelKey: 'customerApp.messages.emoji.categories.nature', icon: '🌿',
    emojis: ['🌞', '🌝', '🌙', '⭐', '☁️', '⛅', '🌧️', '⛈️', '🌈', '❄️', '💧', '🌊', '🌱', '🌿', '🍀', '🍃', '🌳', '🌴', '🌵', '🌻', '🪻', '🐶', '🐱', '🐭', '🐰', '🦊', '🐻', '🐼', '🐯', '🦁', '🐮', '🐷', '🐸', '🐵', '🐘', '🦚', '🦋', '🐝', '🐠', '🦜'],
  },
  {
    key: 'food', labelKey: 'customerApp.messages.emoji.categories.food', icon: '🍛',
    emojis: ['🍛', '🍚', '🍲', '🥘', '🍜', '🍝', '🍕', '🍔', '🍟', '🌮', '🌯', '🥪', '🥗', '🍳', '🥞', '🥐', '🍞', '🧀', '🍎', '🍌', '🍇', '🍉', '🍓', '🥭', '🍍', '🥥', '🍊', '🍋', '🍑', '🍒', '🥕', '🌽', '🍆', '🥔', '🍫', '🍬', '🍩', '🍪', '🍦', '🍨', '☕', '🍵', '🥛', '🧃', '🥤', '🍹'],
  },
  {
    key: 'travel', labelKey: 'customerApp.messages.emoji.categories.travel', icon: '🚗',
    emojis: ['🚗', '🚕', '🚙', '🚌', '🚎', '🏍️', '🛵', '🚲', '🚆', '🚇', '✈️', '🛫', '🚀', '⛵', '🚢', '🏠', '🏡', '🏢', '🏫', '🏥', '🏦', '🏨', '⛪', '🕌', '🛕', '🗼', '🌆', '🌃', '🏖️', '🏔️', '🗻', '🏕️', '📍', '🗺️', '🧭'],
  },
  {
    key: 'symbols', labelKey: 'customerApp.messages.emoji.categories.symbols', icon: '✅',
    emojis: ['✅', '❌', '❎', '✔️', '➕', '➖', '❓', '❗', '‼️', '⚠️', '🚫', '⭕', '🔴', '🟠', '🟡', '🟢', '🔵', '🟣', '⚫', '⚪', '🔔', '🔕', '📞', '📱', '💬', '💭', '🗨️', '📷', '📸', '🎥', '💼', '📚', '🎓', '💰', '💎', '🕐', '⏰', '⌛', '🔒', '🔑', '🆗', '🆕', '🔝'],
  },
];

/** localStorage key remembering the emoji the member used last (shown first in the picker). */
export const EMOJI_RECENT_STORAGE_KEY = 'customer.messages.recentEmoji';

/** How many recent emoji are kept and shown. */
export const EMOJI_RECENT_MAX = 16;

/** A message of at most this many emoji (and nothing else) is shown large, without the usual bubble text size. */
export const EMOJI_ONLY_MAX = 3;
