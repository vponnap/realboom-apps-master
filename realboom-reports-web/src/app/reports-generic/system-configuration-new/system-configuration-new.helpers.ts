import { FileStorageInfo, SystemConfig } from '../../shared/model';
import { STORAGE_SECRET_FIELDS } from './system-configuration-new.constants';

/** Which wizard steps were completed (drives the enabled state of the side menu). */
export interface StepCompletion {
  systemConfig: boolean;
  dataSource: boolean;
  storage: boolean;
  email: boolean;
  reportFormatAndType: boolean;
  review: boolean;
}

export function emptyStepCompletion(): StepCompletion {
  return {
    systemConfig: false,
    dataSource: false,
    storage: false,
    email: false,
    reportFormatAndType: false,
    review: false,
  };
}

/** A step can be opened once it was completed (step 3, the removed e-mail step, does not exist any more). */
export function isStepEnabledFor(completion: StepCompletion, stepNumber: number): boolean {
  switch (stepNumber) {
    case 0:
      return completion.systemConfig;
    case 1:
      return completion.dataSource;
    case 2:
      return completion.storage;
    case 3:
      return completion.reportFormatAndType;
    case 4:
      return completion.review;
    default:
      return false;
  }
}

/** Marks a step done; finishing step 0 also opens the data source step (as the original did). */
export function markStepCompletedOn(completion: StepCompletion, stepNumber: number): void {
  if (stepNumber === 0) completion.systemConfig = true;
  if (stepNumber === 0) completion.dataSource = true;
  if (stepNumber === 1) completion.storage = true;
  if (stepNumber === 2) completion.email = true;
  if (stepNumber === 3) completion.reportFormatAndType = true;
  if (stepNumber === 4) completion.review = true;
}

/** Keys (from `stepKeys`, index = step) of the steps whose completion flag is set. */
export function completedStepKeysOf(
  completion: StepCompletion,
  stepKeys: readonly string[],
  doneFlags: readonly (keyof StepCompletion)[],
): string[] {
  return stepKeys.filter((_, index) => !!doneFlags[index] && completion[doneFlags[index]]);
}

/** Keys of the steps that may not be opened: not enabled by `isEnabled` and not the current one. */
export function lockedStepKeysOf(stepKeys: readonly string[], current: number, isEnabled: (index: number) => boolean): string[] {
  return stepKeys.filter((_, index) => index !== current && !isEnabled(index));
}

/** Returns `previous` when `next` has the same items in the same order (keeps bindings stable between checks). */
export function stableList<T>(previous: T[], next: T[]): T[] {
  return previous.length === next.length && previous.every((v, i) => v === next[i]) ? previous : next;
}

/** A value as the review summary shows it: `fallback` for null, undefined or an empty string. */
export function displayValue(value: unknown, fallback: string): string {
  return value === null || value === undefined || value === '' ? fallback : String(value);
}

/** Minimal shape of a form control read by {@link collectControlIssues}. */
export interface ControlLike {
  invalid: boolean;
  errors: Record<string, unknown> | null;
}

/**
 * Splits the invalid controls into "missing" (a `required` error) and "invalid" (any other error) and returns the label
 * key of each, without duplicates, in form order. Controls without a label key are counted in `unlabelled`.
 */
export function collectControlIssues(
  controls: Record<string, ControlLike>,
  labelKeys: Record<string, string>,
): { missing: string[]; invalid: string[]; unlabelled: number } {
  const missing: string[] = [];
  const invalid: string[] = [];
  let unlabelled = 0;
  for (const [name, control] of Object.entries(controls)) {
    if (!control?.invalid) continue;
    const label = labelKeys[name];
    if (!label) {
      unlabelled++;
      continue;
    }
    const target = control.errors?.['required'] ? missing : invalid;
    if (!target.includes(label)) target.push(label);
  }
  return { missing, invalid, unlabelled };
}

type StorageLike = Partial<FileStorageInfo> | null | undefined;

export function hasCloudMin(v: StorageLike): boolean {
  return !!(v && v.provider === 'CLOUD' && v.accessKeyId && v.secretKey && v.region && v.bucketName);
}

export function hasSftpMin(v: StorageLike): boolean {
  return !!(v && v.provider === 'SFTP' && v.sftpHost && v.sftpPort && v.sftpUser && v.sftpPassword);
}

export function hasMountMin(v: StorageLike): boolean {
  return !!(v && v.provider === 'MOUNT' && v.mountPath);
}

/** Only the storage blocks that carry their minimum fields are sent. */
export function buildFileStorageList(sftp: FileStorageInfo, cloud: FileStorageInfo, mount: FileStorageInfo | null): FileStorageInfo[] {
  const list: FileStorageInfo[] = [];
  if (hasCloudMin(cloud)) list.push(cloud);
  if (hasSftpMin(sftp)) list.push(sftp);
  if (hasMountMin(mount)) list.push(mount as FileStorageInfo);
  return list;
}

/**
 * Whether "Next" is blocked on the storage step: a provider must be picked and its connection test must have passed
 * (when both cloud and SFTP are selected one passing test is enough, as in the original).
 */
export function isStorageStepBlocked(
  hasStorageProvider: boolean | undefined,
  cloudSelected: boolean,
  sftpSelected: boolean,
  cloudVerified: boolean | undefined,
  sftpVerified: boolean | undefined,
): boolean {
  if (!hasStorageProvider) return true;
  if (!cloudSelected && !sftpSelected) return true;
  if (cloudSelected && !sftpSelected) return !cloudVerified;
  if (!cloudSelected && sftpSelected) return !sftpVerified;
  return !(cloudVerified || sftpVerified);
}

/**
 * Applies `transform` (AES-GCM encrypt or decrypt) to every secret of a system configuration, in the original order:
 * storage access key / secret key / SFTP password, mail password, database URI, key store password, AES key.
 * Empty values are left alone.
 */
export async function transformSecretFields(config: SystemConfig, transform: (value: string) => Promise<string>): Promise<void> {
  for (const storage of config.fileStorageInfo || []) {
    for (const field of STORAGE_SECRET_FIELDS) {
      const value = storage[field];
      if (value) {
        storage[field] = await transform(value);
      }
    }
  }
  if (config.mailConfig?.password) {
    config.mailConfig.password = await transform(config.mailConfig.password);
  }
  if (config.databaseConfig?.databaseUri) {
    config.databaseConfig.databaseUri = await transform(config.databaseConfig.databaseUri);
  }
  if (config.databaseConfig?.keyStorePassword) {
    config.databaseConfig.keyStorePassword = await transform(config.databaseConfig.keyStorePassword);
  }
  if (config.aesKey) {
    config.aesKey = await transform(config.aesKey);
  }
}
