// <vtes-part>: a part of a page that scrolls by itself and is where it was after it was moved, hidden or taken off the page and put back. The server
// sets `keep`, what the place is remembered under, and `page`, which of several things it shows: each has its own place.
// <vtes-more>: the end of a list of which there is more; `more` asks for it once that end is near the part's window, again() is called when it came.
const FRAMES = 60;
const places = new Map();

class VtesPart extends HTMLElement {
  constructor() {
    super();
    this._keep = '';
    this._page = '';
    this.addEventListener('scroll', () => {
      if (!this.going && this.clientHeight) places.set(this.key(), this.scrollTop);
    }, { passive: true });
    for (const own of ['wheel', 'pointerdown', 'keydown']) this.addEventListener(own, () => { this.going = null; }, { passive: true });
    this.sizes = new ResizeObserver(() => {
      if (!this.clientHeight) this.hiding = true;
      else if (this.hiding) this.back();
    });
  }

  connectedCallback() {
    this.sizes.observe(this);
    this.back();
  }
  disconnectedCallback() { this.sizes.disconnect(); }

  set keep(v) { this._keep = v || ''; this.back(); }
  get keep() { return this._keep; }
  set page(v) { this._page = v || ''; this.back(true); }
  get page() { return this._page; }
  key() { return this._keep + ' ' + this._page; }

  // to where it was, as soon as there is enough to scroll; any scrolling of the user's own ends it
  back(turned) {
    this.hiding = false;
    const top = places.get(this.key()) || 0;
    if (!top && !turned || !this.isConnected) return;
    const going = this.going = {};
    let left = FRAMES;
    const step = () => {
      if (this.going !== going) return;
      this.scrollTop = top;
      if (Math.abs(this.scrollTop - top) > 1 && --left > 0) requestAnimationFrame(step);
      else requestAnimationFrame(() => { if (this.going === going) this.going = null; });
    };
    requestAnimationFrame(step);
  }
}
customElements.define('vtes-part', VtesPart);

class VtesMore extends HTMLElement {
  connectedCallback() {
    this.style.display = 'block';
    this.watch = new IntersectionObserver(seen => {
      if (seen.some(s => s.isIntersecting)) this.dispatchEvent(new CustomEvent('more'));
    }, { root: this.closest('vtes-part'), rootMargin: '600px' });
    this.watch.observe(this);
  }
  disconnectedCallback() { this.watch.disconnect(); }

  // told anew whether the end is near: the list may still be shorter than the window
  again() {
    this.watch.unobserve(this);
    this.watch.observe(this);
  }
}
customElements.define('vtes-more', VtesMore);
