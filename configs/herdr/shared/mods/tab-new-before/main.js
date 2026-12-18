// Opens a new tab in front of (left of) the shown tab.
// Bound in keys.json as {"command": "mod.open", "args": {"name": "tab-new-before"}}.
// Runs as an invisible 1px overlay: makes the tab, moves it to the old tab's
// position once it appears in spaces(), then closes itself.

import { View, div } from "gpui-kit";
import { run, props, spaces, closeOverlay, checking } from "herdr";

function activeSpace() {
  return spaces().find((s) => s.active) ?? null;
}

export default class TabNewBefore extends View {
  init(_props, cx) {
    this.pending = null;
    if (checking()) return;
    const space = activeSpace();
    const tab = space?.tabs.find((t) => t.active);
    if (!space || !tab) {
      closeOverlay(props().overlay);
      run("tab.new", {});
      return;
    }
    this.pending = { space: space.id, index: tab.index, before: new Set(space.tabs.map((t) => t.id)) };
    run("tab.new", { space: space.id });
    // Safety net: give up after 3 s if the new tab never shows up.
    cx.timer.after(3000, () => this.finish());
  }

  finish() {
    if (!this.pending) return;
    this.pending = null;
    closeOverlay(props().overlay);
  }

  tryMove() {
    const p = this.pending;
    if (!p) return;
    const space = spaces().find((s) => s.id === p.space);
    const fresh = space?.tabs.find((t) => !p.before.has(t.id));
    if (!fresh) return;
    if (fresh.index !== p.index) run("tab.move", { id: fresh.id, index: p.index });
    this.finish();
  }

  render(_cx) {
    this.tryMove();
    return div().size_full();
  }
}
