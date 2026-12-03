/**
 * Class that scopes the portal's design system (see styles/_ops-theme.scss). It sits on <html> when
 * the portal runs standalone, on the remote shell's root element inside Rider_Web, and on every
 * dialog pane the portal opens (those render in the overlay container, outside the shell).
 */
export const OPS_STYLE_SCOPE_CLASS = 'pkm-ops-host';
