/**
 * Records the files the real `file-saver` hands to the browser. file-saver builds an `<a download>` and clicks it, so the
 * clicks on anchors are captured (no navigation happens in jsdom). Module mocks are avoided on purpose: the unit-test
 * runner shares the module registry between spec files, so a `vi.mock('file-saver')` of one file would leak into the others.
 * Call `restore()` (or `vi.restoreAllMocks()`) when done.
 */
export function captureDownloads(): { names: () => string[]; restore: () => void } {
  const names: string[] = [];
  const original = EventTarget.prototype.dispatchEvent;
  const dispatch = vi.spyOn(EventTarget.prototype, 'dispatchEvent').mockImplementation(function (this: EventTarget, event: Event): boolean {
    if (this instanceof HTMLAnchorElement && event.type === 'click') {
      names.push(this.download);
      return true;
    }
    return original.call(this, event);
  });
  const create = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:capture');
  const revoke = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
  return {
    names: () => names,
    restore: () => {
      dispatch.mockRestore();
      create.mockRestore();
      revoke.mockRestore();
    },
  };
}
