/** One thing a person can do from the Wallet home; it only links to a screen that already exists. */
export interface HomeCard {
  /** Translation key of the task, in plain words. */
  titleKey: string;
  /** Translation key of one sentence saying what it is for. */
  descriptionKey: string;
  /** Bootstrap icon class. */
  icon: string;
  /** In-portal path (`/admin/users`), made absolute with the host prefix when shown. */
  path: string;
  /** Screen permission key; the card shows only to someone who may open that screen. */
  permission: string;
  /** True for a screen of Rider_Web itself (not of the wallet portal): the path is used as it is. */
  external?: boolean;
}

export interface HomeSection {
  titleKey: string;
  cards: readonly HomeCard[];
}
