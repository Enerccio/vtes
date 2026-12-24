// <vtes-crop>: chooses the part of a picture that a card shows, by dragging the picture under a window of the card's shape and by a zoom.
// The server sets `src`, `ratio` (the window's width by its height) and `crop` (JSON {x, y, width, height} in fractions of the picture, null for
// its middle); `crop-change` tells the new part, while dragging too.
const MOST = 8;

class VtesCrop extends HTMLElement {
  constructor() {
    super();
    const root = this.attachShadow({ mode: 'open' });
    root.innerHTML = `<style>
      :host { display: block; }
      .view { position: relative; overflow: hidden; width: 100%; max-width: 20em; background: #222; border-radius: var(--lumo-border-radius-m); cursor: grab;
        touch-action: none; outline-offset: 2px; }
      .view.moving { cursor: grabbing; }
      img { position: absolute; max-width: none; user-select: none; -webkit-user-drag: none; }
      label { display: flex; align-items: center; gap: 8px; max-width: 20em; font-size: var(--lumo-font-size-s); color: var(--lumo-secondary-text-color); margin-top: 4px; }
      input { flex: 1; min-width: 0; }
    </style>
    <div class="view" tabindex="0" role="group" aria-label="The part of the picture that the card shows: arrow keys move it, plus and minus zoom"><img alt="" draggable="false"></div>
    <label>Zoom <input type="range" min="0" max="100" value="0" aria-label="Zoom"></label>`;
    this.view = root.querySelector('.view');
    this.img = root.querySelector('img');
    this.range = root.querySelector('input');
    this._ratio = 1;
    this.shown = null; // {x, y, width, height}
    this.fingers = new Map();
    this.img.addEventListener('load', () => this.draw());
    this.range.addEventListener('input', () => this.zoom(Math.pow(MOST, this.range.value / 100)));
    this.view.addEventListener('wheel', e => { e.preventDefault(); this.zoom(this.scale() * Math.exp(-e.deltaY / 400)); }, { passive: false });
    this.view.addEventListener('pointerdown', e => {
      this.view.setPointerCapture(e.pointerId);
      this.fingers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      this.view.classList.add('moving');
    });
    this.view.addEventListener('pointermove', e => this.move(e));
    for (const end of ['pointerup', 'pointercancel']) {
      this.view.addEventListener(end, e => { this.fingers.delete(e.pointerId); if (!this.fingers.size) this.view.classList.remove('moving'); });
    }
    this.view.addEventListener('keydown', e => this.key(e));
    this.resizer = new ResizeObserver(() => this.draw());
  }

  connectedCallback() { this.resizer.observe(this.view); }
  disconnectedCallback() { this.resizer.disconnect(); }

  set src(v) {
    if (v) this.img.src = new URL(v, document.baseURI).href;
  }
  set ratio(v) { this._ratio = v || 1; this.view.style.aspectRatio = String(this._ratio); this.draw(); }
  set crop(json) {
    if (this.fingers.size) return;
    this.shown = json ? JSON.parse(json) : null;
    this.draw();
  }

  // the largest part of the window's shape, in fractions of the picture
  whole() {
    const w = this.img.naturalWidth, h = this.img.naturalHeight;
    return w / h > this._ratio ? { width: h * this._ratio / w, height: 1 } : { width: 1, height: w / this._ratio / h };
  }

  now() {
    const m = this.whole();
    const p = this.shown;
    if (!p) return { x: (1 - m.width) / 2, y: (1 - m.height) / 2, width: m.width, height: m.height };
    const k = Math.min(p.width / m.width, p.height / m.height); // of its shape, whatever it was
    const width = m.width * k, height = m.height * k;
    return { x: p.x + (p.width - width) / 2, y: p.y + (p.height - height) / 2, width, height };
  }

  scale() { return this.whole().width / this.now().width; }

  draw() {
    if (!this.img.naturalWidth) return;
    const p = this.now();
    const w = this.view.clientWidth / p.width, h = this.view.clientHeight / p.height;
    Object.assign(this.img.style, { width: w + 'px', height: h + 'px', left: -p.x * w + 'px', top: -p.y * h + 'px' });
    this.range.value = 100 * Math.log(this.scale()) / Math.log(MOST);
  }

  set(p) {
    this.shown = { x: Math.max(0, Math.min(1 - p.width, p.x)), y: Math.max(0, Math.min(1 - p.height, p.y)), width: p.width, height: p.height };
    this.draw();
    if (this.timer) return;
    this.timer = setTimeout(() => {
      this.timer = 0;
      this.dispatchEvent(new CustomEvent('crop-change', { detail: { crop: JSON.stringify(this.shown) } }));
    }, 60);
  }

  zoom(to) {
    if (!this.img.naturalWidth) return;
    const k = Math.max(1, Math.min(MOST, to)), m = this.whole(), p = this.now();
    const width = m.width / k, height = m.height / k;
    this.set({ x: p.x + (p.width - width) / 2, y: p.y + (p.height - height) / 2, width, height });
  }

  move(e) {
    const was = this.fingers.get(e.pointerId);
    if (!was || !this.img.naturalWidth) return;
    const others = [...this.fingers.entries()].filter(([id]) => id !== e.pointerId).map(([, f]) => f);
    const p = this.now();
    if (others.length) { // two fingers: their distance zooms
      const far = f => Math.hypot(f.x - others[0].x, f.y - others[0].y);
      const before = far(was);
      this.fingers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (before > 5) this.zoom(this.scale() * far({ x: e.clientX, y: e.clientY }) / before);
      return;
    }
    this.fingers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    this.set({ ...p, x: p.x - (e.clientX - was.x) / this.view.clientWidth * p.width, y: p.y - (e.clientY - was.y) / this.view.clientHeight * p.height });
  }

  key(e) {
    const p = this.img.naturalWidth ? this.now() : null, by = 0.03;
    if (!p) return;
    const d = { ArrowLeft: [-by, 0], ArrowRight: [by, 0], ArrowUp: [0, -by], ArrowDown: [0, by] }[e.key];
    if (d) {
      this.set({ ...p, x: p.x + d[0] * p.width, y: p.y + d[1] * p.height });
    } else if (e.key === '+' || e.key === '=') {
      this.zoom(this.scale() * 1.1);
    } else if (e.key === '-') {
      this.zoom(this.scale() / 1.1);
    } else {
      return;
    }
    e.preventDefault();
  }
}
customElements.define('vtes-crop', VtesCrop);
