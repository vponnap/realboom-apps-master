export interface ConfirmDialogSelectOption {
  value: string;
  label: string;
}

/** What the portal's screens ask of a confirmation dialog (AppDialogService maps it onto RouAppDialog). */
export interface ConfirmDialogData {
  icon?: string;
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  destructive?: boolean;
  /** Show a free-text notes field and return its value on confirm. */
  withNotes?: boolean;
  notesLabel?: string;
  notesRequired?: boolean;
  /** Show a single-select dropdown and return its value on confirm. */
  selectOptions?: ConfirmDialogSelectOption[];
  selectLabel?: string;
  selectRequired?: boolean;
}
