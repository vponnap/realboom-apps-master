import { FileStorageInfo, SystemConfig } from '../../shared/model';
import { AesAlgorithmService } from '../../shared/service/aes-algorithm.service';
import { STEP_DONE_FLAGS } from './system-configuration-new.constants';
import {
  buildFileStorageList,
  collectControlIssues,
  completedStepKeysOf,
  displayValue,
  lockedStepKeysOf,
  stableList,
  emptyStepCompletion,
  hasCloudMin,
  hasMountMin,
  hasSftpMin,
  isStepEnabledFor,
  isStorageStepBlocked,
  markStepCompletedOn,
  transformSecretFields,
} from './system-configuration-new.helpers';

/** A random 256-bit key in the base64 form the backend hands out. */
function newAesKey(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  return btoa(String.fromCharCode(...bytes));
}

function configWithSecrets(): SystemConfig {
  const config = new SystemConfig();
  config.aesKey = 'config-aes-key';
  config.databaseConfig.databaseUri = 'mongodb://user:pass@host:27017/db';
  config.databaseConfig.keyStorePassword = 'Passw0rdOk';
  config.mailConfig.password = 'mail-password';
  const cloud = new FileStorageInfo();
  cloud.provider = 'CLOUD';
  cloud.accessKeyId = 'AKIAIOSFODNN7EXAMPLE';
  cloud.secretKey = 'wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY';
  cloud.bucketName = 'bucket';
  const sftp = new FileStorageInfo();
  sftp.provider = 'SFTP';
  sftp.sftpPassword = 'sftp-password';
  config.fileStorageInfo = [cloud, sftp];
  return config;
}

describe('system configuration helpers', () => {
  describe('steps', () => {
    it('opens a step only after it was completed', () => {
      const completion = emptyStepCompletion();
      expect([0, 1, 2, 3, 4].map((s) => isStepEnabledFor(completion, s))).toEqual([false, false, false, false, false]);
      expect(isStepEnabledFor(completion, 99)).toBe(false);
    });

    it('completing step 0 also opens the data source step', () => {
      const completion = emptyStepCompletion();
      markStepCompletedOn(completion, 0);
      expect(completion.systemConfig).toBe(true);
      expect(completion.dataSource).toBe(true);
      expect(isStepEnabledFor(completion, 1)).toBe(true);
      expect(isStepEnabledFor(completion, 2)).toBe(false);
    });

    it('step 1 completes storage, step 3 the report format, step 4 the review', () => {
      const completion = emptyStepCompletion();
      markStepCompletedOn(completion, 1);
      markStepCompletedOn(completion, 3);
      markStepCompletedOn(completion, 4);
      expect(isStepEnabledFor(completion, 2)).toBe(true);
      expect(isStepEnabledFor(completion, 3)).toBe(true);
      expect(isStepEnabledFor(completion, 4)).toBe(true);
    });
  });

  describe('storage step', () => {
    it('needs a provider and a passed connection test', () => {
      expect(isStorageStepBlocked(false, true, false, true, false)).toBe(true);
      expect(isStorageStepBlocked(true, false, false, true, true)).toBe(true);
      expect(isStorageStepBlocked(true, true, false, false, undefined)).toBe(true);
      expect(isStorageStepBlocked(true, true, false, true, undefined)).toBe(false);
      expect(isStorageStepBlocked(true, false, true, undefined, false)).toBe(true);
      expect(isStorageStepBlocked(true, false, true, undefined, true)).toBe(false);
    });

    it('with cloud and SFTP selected one passed test is enough', () => {
      expect(isStorageStepBlocked(true, true, true, false, false)).toBe(true);
      expect(isStorageStepBlocked(true, true, true, true, false)).toBe(false);
      expect(isStorageStepBlocked(true, true, true, false, true)).toBe(false);
    });

    it('only sends storage blocks that carry their minimum fields', () => {
      const cloud = Object.assign(new FileStorageInfo(), { provider: 'CLOUD', accessKeyId: 'a', secretKey: 's', region: 'r', bucketName: 'b' });
      const sftpIncomplete = Object.assign(new FileStorageInfo(), { provider: 'SFTP', sftpHost: 'h' });
      const mount = Object.assign(new FileStorageInfo(), { provider: 'MOUNT', mountPath: '/data' });
      expect(hasCloudMin(cloud)).toBe(true);
      expect(hasCloudMin({ ...cloud, region: '' })).toBe(false);
      expect(hasSftpMin(sftpIncomplete)).toBe(false);
      expect(hasMountMin(mount)).toBe(true);
      expect(hasMountMin(null)).toBe(false);
      expect(buildFileStorageList(sftpIncomplete, cloud, mount)).toEqual([cloud, mount]);
      expect(buildFileStorageList(sftpIncomplete, new FileStorageInfo(), null)).toEqual([]);
    });
  });

  describe('secret fields (real WebCrypto AES-GCM through AesAlgorithmService)', () => {
    const aes = new AesAlgorithmService();
    const key = newAesKey();

    it('encrypts every secret and decrypts it back to the original', async () => {
      const original = configWithSecrets();
      const config = configWithSecrets();

      await transformSecretFields(config, (v) => aes.encryptAESGCM(v, key));

      expect(config.aesKey).not.toBe(original.aesKey);
      expect(config.databaseConfig.databaseUri).not.toBe(original.databaseConfig.databaseUri);
      expect(config.databaseConfig.keyStorePassword).not.toBe(original.databaseConfig.keyStorePassword);
      expect(config.mailConfig.password).not.toBe(original.mailConfig.password);
      expect(config.fileStorageInfo[0].accessKeyId).not.toBe(original.fileStorageInfo[0].accessKeyId);
      expect(config.fileStorageInfo[0].secretKey).not.toBe(original.fileStorageInfo[0].secretKey);
      expect(config.fileStorageInfo[1].sftpPassword).not.toBe(original.fileStorageInfo[1].sftpPassword);

      await transformSecretFields(config, (v) => aes.decryptAESGCM(v, key));
      expect(config).toEqual(original);
    });

    it('does not double-encrypt a value that is already encrypted', async () => {
      const config = configWithSecrets();
      await transformSecretFields(config, (v) => aes.encryptAESGCM(v, key));
      const once = config.aesKey;
      await transformSecretFields(config, (v) => aes.encryptAESGCM(v, key));
      expect(config.aesKey).toBe(once);
    });

    it('leaves empty secrets alone and does not touch non-secret fields', async () => {
      const config = new SystemConfig();
      config.productName = 'Switch';
      config.databaseConfig.dremioDatabaseUri = 'dremio://host';
      config.databaseConfig.password = 'dremio-password';
      const transform = vi.fn(async (v: string) => `enc(${v})`);
      await transformSecretFields(config, transform);
      expect(transform).not.toHaveBeenCalled();
      expect(config.databaseConfig.password).toBe('dremio-password');
      expect(config.productName).toBe('Switch');
    });

    it('encrypts in the original order: storage, mail, database uri, key store password, aes key', async () => {
      const order: string[] = [];
      await transformSecretFields(configWithSecrets(), async (v) => {
        order.push(v);
        return v;
      });
      expect(order).toEqual([
        'AKIAIOSFODNN7EXAMPLE',
        'wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY',
        'sftp-password',
        'mail-password',
        'mongodb://user:pass@host:27017/db',
        'Passw0rdOk',
        'config-aes-key',
      ]);
    });
  });
});

describe('step rail and "Next" reason helpers', () => {
  const keys = ['application', 'dataSource', 'storage', 'reportFormat', 'review'];

  it('maps the (shifted) completion flags to the keys of the finished steps', () => {
    const completion = emptyStepCompletion();
    expect(completedStepKeysOf(completion, keys, STEP_DONE_FLAGS)).toEqual([]);
    markStepCompletedOn(completion, 0);
    // finishing step 0 also opens step 1 (dataSource flag), but only step 0 is done
    expect(completedStepKeysOf(completion, keys, STEP_DONE_FLAGS)).toEqual(['application']);
    markStepCompletedOn(completion, 1);
    markStepCompletedOn(completion, 2);
    expect(completedStepKeysOf(completion, keys, STEP_DONE_FLAGS)).toEqual(['application', 'dataSource', 'storage']);
    expect(completedStepKeysOf(completion, [...keys, 'extra'], STEP_DONE_FLAGS)).toEqual(['application', 'dataSource', 'storage']);
  });

  it('locks every step the wizard would refuse, except the current one', () => {
    const enabled = new Set([0, 1]);
    expect(lockedStepKeysOf(keys, 0, (i) => enabled.has(i))).toEqual(['storage', 'reportFormat', 'review']);
    expect(lockedStepKeysOf(keys, 2, (i) => enabled.has(i))).toEqual(['reportFormat', 'review']);
  });

  it('keeps the previous array when the content did not change', () => {
    const previous = ['a', 'b'];
    expect(stableList(previous, ['a', 'b'])).toBe(previous);
    const changed = ['a', 'c'];
    expect(stableList(previous, changed)).toBe(changed);
    const longer = ['a', 'b', 'c'];
    expect(stableList(previous, longer)).toBe(longer);
  });

  it('splits invalid controls into missing and invalid label keys, without duplicates', () => {
    const labels = { name: 'k.name', desc: 'k.desc', user: 'k.user', user2: 'k.user', port: 'k.port' };
    const result = collectControlIssues(
      {
        name: { invalid: true, errors: { required: true } },
        desc: { invalid: false, errors: null },
        user: { invalid: true, errors: { required: true } },
        user2: { invalid: true, errors: { required: true } },
        port: { invalid: true, errors: { pattern: { requiredPattern: 'x' } } },
        other: { invalid: true, errors: { required: true } },
      },
      labels,
    );
    expect(result).toEqual({ missing: ['k.name', 'k.user'], invalid: ['k.port'], unlabelled: 1 });
    expect(collectControlIssues({}, labels)).toEqual({ missing: [], invalid: [], unlabelled: 0 });
  });

  it('shows a fallback for empty values and the value otherwise', () => {
    expect(displayValue(undefined, '-')).toBe('-');
    expect(displayValue(null, '-')).toBe('-');
    expect(displayValue('', '-')).toBe('-');
    expect(displayValue(0, '-')).toBe('0');
    expect(displayValue('x', '-')).toBe('x');
  });
});
