import { describe, expect, it } from 'vitest';

import { unwrapUamEnvelope } from './uam-envelope';

describe('unwrapUamEnvelope', () => {
  it('returns the payload of a successful answer', () => {
    expect(unwrapUamEnvelope({ success: true, responseObject: [1, 2] }, 'fallback')).toEqual([1, 2]);
  });

  it('throws UAM\'s own message when it says it failed', () => {
    try {
      unwrapUamEnvelope({ success: false, message: 'Role not found' }, 'fallback');
      expect.unreachable('should have thrown');
    } catch (error) {
      expect((error as { error: { message: string } }).error.message).toBe('Role not found');
    }
  });

  it('uses the fallback message when UAM gave none', () => {
    try {
      unwrapUamEnvelope({ success: false }, 'The staff list could not be loaded');
      expect.unreachable('should have thrown');
    } catch (error) {
      expect((error as { error: { message: string } }).error.message).toBe('The staff list could not be loaded');
    }
  });
});
