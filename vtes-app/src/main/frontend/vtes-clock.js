// <vtes-clock>: a time that runs down. `millis`: what is left now, -1 for a clock that shows nothing; `more`: what comes after it (a reserve), which it goes over to; `bar`: how long
// the whole was, to show it as a bar that empties instead of figures. Setting `millis` starts it anew. The server alone decides what happens when it is up.
class VtesClock extends HTMLElement {
  constructor() {
    super();
    this.attachShadow({ mode: 'open' }).innerHTML = `<style>
      :host { display: inline-block; font-variant-numeric: tabular-nums; }
      :host([hidden]) { display: none; }
      .bar { width: 6em; height: 6px; border-radius: 3px; background: var(--lumo-contrast-20pct); overflow: hidden; }
      .bar > div { height: 100%; background: var(--lumo-primary-color); }
      .more { color: var(--lumo-error-text-color); }
    </style><span></span>`;
    this.span = this.shadowRoot.querySelector('span');
    this._more = -1;
    this._bar = 0;
  }
  set more(v) { this._more = v; }
  set bar(v) { this._bar = v; }
  set millis(v) { this._millis = v; this.from = performance.now(); this.tick(); }
  connectedCallback() { this.timer = setInterval(() => this.tick(), 200); }
  disconnectedCallback() { clearInterval(this.timer); }
  tick() {
    const v = this._millis;
    this.hidden = !(v >= 0);
    if (this.hidden) return;
    let left = v - (performance.now() - this.from);
    if (this._bar > 0) {
      if (!this.fill) { this.span.innerHTML = '<div class="bar"><div></div></div>'; this.fill = this.span.querySelector('.bar > div'); }
      this.fill.style.width = Math.max(0, Math.min(100, 100 * left / this._bar)) + '%';
      return;
    }
    this.fill = null;
    const more = left < 0 && this._more > 0;
    if (more) left += this._more;
    const s = Math.max(0, Math.ceil(left / 1000));
    this.span.className = more ? 'more' : '';
    this.span.textContent = (more ? 'reserve ' : '') + Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
  }
}
customElements.define('vtes-clock', VtesClock);
