import { StorageProvider } from '../../shared/model';
import { SYSTEM_CONFIG_I18N } from '../system-configuration-new/system-configuration-new.constants';

/** Prefix of the translation keys used by the read-only system configuration dialog. */
export const SYSTEM_CONFIG_VIEW_I18N = `${SYSTEM_CONFIG_I18N}.view`;

/** CSS class of the dialog root; the component styles are scoped under it (the dialog renders in the overlay). */
export const SYSTEM_CONFIG_VIEW_CLASS = 'rpt-system-config-view';

/** Storage provider cards known to the viewer (kept as in the original: the on-premise key is LOCAL here). */
export const VIEW_STORAGE_PROVIDERS: StorageProvider[] = [
  { key: 'CLOUD', title: 'Cloud Storage', subtitle: 'AWS S3 cloud storage', icon: 'bi bi-cloud', colorClass: 'cloud-theme' },
  { key: 'LOCAL', title: 'Local Storage', subtitle: 'On-premise directory', icon: 'bi bi-hdd', colorClass: 'local-theme' },
  { key: 'SFTP', title: 'SFTP Server', subtitle: 'Remote SFTP storage', icon: 'bi bi-server', colorClass: 'sftp-theme' },
];
