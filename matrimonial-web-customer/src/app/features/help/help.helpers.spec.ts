import { describe, expect, it } from 'vitest';
import { contactChannels, dialable } from './help.helpers';

describe('help.helpers', () => {
  it('keeps only the digits of a phone number, and a leading +', () => {
    expect(dialable('+91 98765-43210')).toBe('+919876543210');
    expect(dialable('(040) 2345 6789')).toBe('04023456789');
  });

  it('lists only the support channels that are configured', () => {
    expect(contactChannels({})).toEqual([]);
    expect(contactChannels({ supportEmail: '  ', supportPhone: '' })).toEqual([]);
    const some = contactChannels({ supportEmail: 'help@example.com', supportPhone: '+91 98765 43210' });
    expect(some.map((c) => c.key)).toEqual(['email', 'phone']);
    expect(some[0].href).toBe('mailto:help@example.com');
    expect(some[1].href).toBe('tel:+919876543210');
  });

  it('builds the WhatsApp link without the + or spaces', () => {
    const [wa] = contactChannels({ supportWhatsapp: '+91 98765 43210' });
    expect(wa.href).toBe('https://wa.me/919876543210');
  });
});
