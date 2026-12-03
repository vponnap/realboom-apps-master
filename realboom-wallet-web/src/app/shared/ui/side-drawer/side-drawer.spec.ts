import { SideDrawer } from './side-drawer';
import { DRAWER_DEFAULT_WIDTH } from '../ui.constants';

describe('SideDrawer', () => {
  it('starts closed with the default width', () => {
    const d = new SideDrawer();
    expect(d.open).toBe(false);
    expect(d.width).toBe(DRAWER_DEFAULT_WIDTH);
  });
  it('emits closed when the close button is used', () => {
    const d = new SideDrawer();
    let emitted = 0;
    d.closed.subscribe(() => emitted++);
    d.close();
    expect(emitted).toBe(1);
  });
  it('closes on Escape only while open', () => {
    const d = new SideDrawer();
    let emitted = 0;
    d.closed.subscribe(() => emitted++);
    d.onEscape();
    expect(emitted).toBe(0);
    d.open = true;
    d.onEscape();
    expect(emitted).toBe(1);
  });
});
