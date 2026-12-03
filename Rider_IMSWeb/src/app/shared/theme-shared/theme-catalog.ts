import { ThemeId } from './theme.service';

export interface ThemeCatalogEntry {
  id: ThemeId;
  name: string;
  mode: string;
  sidebar: string;
  surface: string;
  bar: string;
  cardBg: string;
  cardBorder: string;
  accent: string;
}

/** Single source of truth for the theme-picker swatches shown on both apps' Profile pages. */
export const THEME_CATALOG: ThemeCatalogEntry[] = [
  { id: 'light', name: 'Classic Light', mode: 'Light', sidebar: '#1e3a8a', surface: '#eef2ff', bar: '#f97316', cardBg: '#ffffff', cardBorder: '#dbeafe', accent: '#f97316' },
  { id: 'dark', name: 'Midnight Dark', mode: 'Dark', sidebar: '#0f172a', surface: '#1e293b', bar: '#3b82f6', cardBg: '#0f172a', cardBorder: '#334155', accent: '#3b82f6' },
  { id: 'ocean', name: 'Ocean Blue', mode: 'Light', sidebar: '#0c4a6e', surface: '#e0f2fe', bar: '#0ea5e9', cardBg: '#ffffff', cardBorder: '#bae6fd', accent: '#0ea5e9' },
  { id: 'forest', name: 'Emerald Forest', mode: 'Light', sidebar: '#064e3b', surface: '#ecfdf5', bar: '#10b981', cardBg: '#ffffff', cardBorder: '#a7f3d0', accent: '#10b981' },
];
