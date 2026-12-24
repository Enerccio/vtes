// <vtes-script>: the text of a card script, with line numbers and marks where the compiler has something to say. A plain text field
// underneath, so everything a browser's field can do works. The server sets `value` (without taking the caret away), `marks`
// ([{line, error, text}]) and `readonly`; `script-change` {value} tells what was typed a moment after the last key. What the server
// sets while something is typed that it doesn't know yet is not taken: what is typed goes first.
const DELAY = 15;
const LINE = 19;

class VtesScript extends HTMLElement {
  constructor() {
    super();
    const root = this.attachShadow({ mode: 'open' });
    root.innerHTML = `<style>
      :host { display: block; position: relative; box-sizing: border-box; min-height: 8em; border: 1px solid var(--lumo-contrast-20pct); border-radius: var(--lumo-border-radius-m);
        overflow: hidden; background: var(--lumo-base-color); }
      :host(:focus-within) { border-color: var(--lumo-primary-color-50pct); }
      .all { position: absolute; inset: 0; display: flex; font: 13px/${LINE}px ui-monospace, Menlo, Consolas, monospace; }
      .lines { flex: none; overflow: hidden; text-align: right; color: var(--lumo-tertiary-text-color); background: var(--lumo-contrast-5pct);
        padding: 8px 6px 8px 8px; user-select: none; box-sizing: border-box; min-width: 3.2em; }
      .lines div { height: ${LINE}px; }
      .lines .warning, .lines .error { cursor: pointer; font-weight: bold; border-radius: 3px; }
      .lines .warning { color: var(--lumo-warning-text-color, #8a6200); background: rgba(255, 190, 0, 0.25); }
      .lines .error { color: var(--lumo-error-contrast-color, white); background: var(--lumo-error-color); }
      textarea { flex: 1; min-width: 0; border: 0; outline: 0; resize: none; margin: 0; padding: 8px; font: inherit; tab-size: 2; white-space: pre;
        color: var(--lumo-body-text-color); background: transparent; overflow: auto; box-sizing: border-box; }
    </style>
    <div class="all"><div class="lines" aria-hidden="true"></div><textarea spellcheck="false" autocapitalize="off" autocomplete="off" wrap="off"></textarea></div>`;
    this.lines = root.querySelector('.lines');
    this.area = root.querySelector('textarea');
    this.area.setAttribute('aria-label', 'Script');
    this._marks = [];
    this.timer = 0;
    this.count = 0;
    this.area.addEventListener('input', () => { this.number(); this.later(); });
    this.area.addEventListener('scroll', () => { this.lines.scrollTop = this.area.scrollTop; });
    this.area.addEventListener('blur', () => this.tell());
    this.area.addEventListener('keydown', e => this.key(e));
    this.number();
  }

  set value(v) {
    if (this.timer || v === this.area.value) return; // what is typed here goes first
    const { selectionStart: from, selectionEnd: to, scrollTop, scrollLeft } = this.area;
    this.area.value = v == null ? '' : v;
    this.area.setSelectionRange(from, to);
    this.area.scrollTop = scrollTop;
    this.area.scrollLeft = scrollLeft;
    this.number();
  }
  get value() { return this.area.value; }

  set marks(json) {
    this._marks = json ? JSON.parse(json) : [];
    this.count = 0;
    this.number();
  }
  set readonly(on) { this.area.readOnly = !!on; }

  // the numbers beside the lines, those with a message marked
  number() {
    const n = this.area.value.split('\n').length;
    if (n === this.count) return;
    this.count = n;
    const by = new Map();
    for (const m of this._marks) {
      const old = by.get(m.line);
      if (!old || m.error && !old.error) by.set(m.line, m);
    }
    this.lines.textContent = '';
    for (let i = 1; i <= n; i++) {
      const d = document.createElement('div');
      d.textContent = i;
      const m = by.get(i);
      if (m) {
        d.className = m.error ? 'error' : 'warning';
        d.title = m.text;
        d.addEventListener('click', () => this.goTo(i, 1));
      }
      this.lines.appendChild(d);
    }
    const end = document.createElement('div'); // room for the field's scroll bar
    this.lines.appendChild(end);
    this.lines.scrollTop = this.area.scrollTop;
  }

  later() {
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.tell(), DELAY);
  }

  tell() {
    if (!this.timer) return;
    clearTimeout(this.timer);
    this.timer = 0;
    this.dispatchEvent(new CustomEvent('script-change', { detail: { value: this.area.value } }));
  }

  insert(text) {
    if (!document.execCommand('insertText', false, text)) { // keeps the browser's undo
      this.area.setRangeText(text, this.area.selectionStart, this.area.selectionEnd, 'end');
      this.area.dispatchEvent(new Event('input'));
    }
  }

  key(e) {
    if (e.key === 'Escape') {
      this.leaving = true; // Escape, then Tab leaves the field
      return;
    }
    if (this.area.readOnly || e.ctrlKey || e.metaKey || e.altKey || e.isComposing) return;
    const { value: v, selectionStart: from, selectionEnd: to } = this.area;
    const start = v.lastIndexOf('\n', from - 1) + 1;
    if (e.key === 'Tab' && !this.leaving) {
      e.preventDefault();
      if (from === to && !e.shiftKey) {
        this.insert('  ');
      } else {
        const text = v.slice(start, to);
        const now = e.shiftKey ? text.replace(/^ {1,2}/gm, '') : text.replace(/^/gm, '  ');
        if (now !== text) {
          this.area.setSelectionRange(start, to);
          this.insert(now);
          this.area.setSelectionRange(from === to ? Math.max(start, from - (text.length - now.length)) : start, from === to ? Math.max(start, from - (text.length - now.length)) : start + now.length);
        }
      }
    } else if (e.key === 'Enter') {
      e.preventDefault();
      const indent = v.slice(start, from).match(/^ */)[0];
      this.insert('\n' + indent + (/\{\s*$/.test(v.slice(start, from)) ? '  ' : ''));
    }
    if (e.key !== 'Shift') this.leaving = false;
  }

  // puts the caret there and the line in sight
  goTo(line, column) {
    const lines = this.area.value.split('\n');
    const l = Math.max(1, Math.min(line, lines.length));
    let at = 0;
    for (let i = 0; i < l - 1; i++) at += lines[i].length + 1;
    at += Math.max(0, Math.min(column - 1, lines[l - 1].length));
    this.area.focus();
    this.area.setSelectionRange(at, at);
    this.area.scrollTop = Math.max(0, (l - 1) * LINE - this.area.clientHeight / 2);
    this.area.scrollLeft = Math.max(0, (column - 40) * 8);
  }
}
customElements.define('vtes-script', VtesScript);
