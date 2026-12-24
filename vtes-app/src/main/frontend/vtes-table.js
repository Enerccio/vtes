// <vtes-table>: the table of a VTES game drawn on a canvas. Each card is drawn with its image (card-image/<id>.jpg,
// served to logged-in users only) once it has loaded, or as a coloured card with its name when there is none; hovering a
// card shows its image large. The server sets `state` to a JSON snapshot
// (vtes-app TableSnapshot.toJson); the element redraws on every change and on resize. The seats sit around the table as
// at a real one: a regular polygon (two face each other, three a triangle, four a square...), each seat turned to face its
// Methuselah, and `viewSeat` is the one at the bottom, read straight. Each seat has its ready region nearest the middle,
// then torpor, cards in play, the uncontrolled region and the hand in one row, then a line with the Methuselah. Locked
// cards are turned sideways, and cards on a minion are tucked under it with their titles showing, as at a table; life
// counters (allies, retainers) are green.
//
// Playing (`prompt`, a JSON of what the game asks the player, vtes-app Prompt.toJson): the cards the options are about are
// highlighted and the option is written on the card; a click opens the card's options, a hand card can also be dragged
// onto the table to play it. Options that are not about a card are buttons in the bar under the table. The highlight is
// steady when the game waits (orange: it must be answered, gold: the player's own move or a decision) and flashes lightly
// when it does not (a `window`: it passes by itself after `graceMs`). The answer goes out as the `vtes-answer` event.
//
// Touch: a tap on a card with options opens them; on another card, or a finger held on any, it shows the card large. Two
// fingers zoom and move the table, one moves it once it is zoomed in (before that the page scrolls). Where the table is the
// page (`fills`) and the window is small, one finger always moves the table, and the seats lie one by one, upright and as
// wide as the window (`seatBySeat`), instead of around the middle.

const KIND = {
  vampire: '#6b1d24', imbued: '#6b4a1d', ally: '#25502f', retainer: '#2f4f4f', equipment: '#34455e',
  master: '#4a2f63', event: '#5e3a2a', political_action: '#6a5a1c', action: '#4f3a28',
  action_modifier: '#3d3d55', reaction: '#28485a', combat: '#5a2a2a', card: '#3a3a3a',
};

// a phone or a small tablet; the style sheet (shared-styles.css, "compact pages") has the same numbers
const SMALL = '(max-width: 900px), (max-height: 500px) and (pointer: coarse)';
const LINE = 40; // the height of the line with the turn over the seats that lie one by one
const HOLD_MS = 450; // a finger held this long on a card shows it

class VtesTable extends HTMLElement {
  constructor() {
    super();
    const root = this.attachShadow({ mode: 'open' });
    root.innerHTML = '<style>:host{display:flex;flex-direction:column;min-height:300px;overflow:hidden}'
      + '.stage{position:relative;flex:1;min-height:0;overflow:hidden}'
      + 'canvas{position:absolute;inset:0;width:100%;height:100%}'
      + 'img.preview{position:absolute;display:none;width:240px;border-radius:12px;box-shadow:0 6px 24px rgba(0,0,0,.7);pointer-events:none;z-index:2}'
      + '.drafted{position:absolute;display:none;box-sizing:border-box;width:240px;padding:8px 10px;border-radius:8px;background:#102a18;border:1px solid #d8c070;color:#e6f0e6;font:13px system-ui,sans-serif;white-space:pre-line;pointer-events:none;z-index:2}'
      + '.modal{position:absolute;inset:0;display:none;background:rgba(0,0,0,.6);z-index:3;align-items:center;justify-content:center}'
      + '.panel{background:#102a18;border:1px solid #8a8a5a;border-radius:10px;max-width:90%;max-height:85%;display:flex;flex-direction:column;color:#e6f0e6;font:14px system-ui,sans-serif}'
      + '.panel h3{margin:0;padding:10px 14px;display:flex;justify-content:space-between;font-size:15px}'
      + '.panel button{background:none;border:0;color:inherit;font-size:18px;cursor:pointer}'
      + '.grid{overflow:auto;padding:0 14px 14px;display:flex;flex-wrap:wrap;gap:8px}'
      + '.grid img{position:static;display:block;width:130px;pointer-events:auto;box-shadow:none;border-radius:8px}'
      + '.modal.whole{position:fixed;z-index:1000}.modal.whole .panel button{min-width:44px;min-height:44px}.modal .about{white-space:pre-line;max-width:340px;padding:0 14px 10px;color:#cfd8cf}'
      + '.modal.whole .panel h3{align-items:center;padding:2px 4px 2px 14px}.modal.whole .panel.one .grid{padding:0 14px 14px;justify-content:center}'
      + '.modal .grid img.large{width:min(340px,80vw,calc((100dvh - 130px)*.715))}'
      + '@media (pointer:coarse){.menu button,.bar button{min-height:44px;font-size:15px}}'
      + '.menu{position:absolute;display:none;z-index:4;background:#102a18;border:1px solid #d8c070;border-radius:8px;padding:4px;min-width:170px;max-width:340px;max-height:60%;overflow:auto;box-shadow:0 6px 20px rgba(0,0,0,.6);font:13px system-ui,sans-serif}'
      + '.menu .head{padding:3px 8px;color:#9fb8a4;font-size:11px;text-transform:uppercase;letter-spacing:.04em}'
      + '.menu button,.bar button{font:13px system-ui,sans-serif;color:#f2f6f2;background:#1d4a2c;border:1px solid #3f7a52;border-radius:6px;padding:4px 10px;cursor:pointer}'
      + '.menu button{display:block;width:100%;text-align:left;margin:2px 0}'
      + '.menu button:hover,.bar button:hover{background:#2a6a40}'
      + '.menu button.later{border-style:dashed;color:#e8d79a}'
      + '.bar{display:none;flex-wrap:wrap;gap:6px;align-items:center;padding:6px 10px;background:#0d2214;border-top:1px solid #3b5a42;color:#e6f0e6;font:13px system-ui,sans-serif;position:relative}'
      + '.bar.on{display:flex}'
      + '.bar .msg{flex:1 1 240px;min-width:0}.bar .notice{color:#ffb38a}'
      + '.bar .tag{display:inline-block;margin-right:8px;padding:1px 8px;border-radius:10px;font-size:11px;font-weight:bold;text-transform:uppercase;color:#14210f}'
      + '.tag.mandatory{background:#ff8a1f}.tag.turn,.tag.decision{background:#ffd27a}.tag.window{background:#8fd3ff}'
      + '.bar button.pass{background:#4a3a14;border-color:#b89a3c;font-weight:bold}.bar button.pass:hover{background:#6a5420}'
      + '.bar button.flash{animation:flash 1.1s ease-in-out infinite}'
      + '.bar button[disabled]{opacity:.5;cursor:default}'
      + '.bar .timer{position:absolute;left:0;bottom:0;height:3px;background:#8fd3ff;width:100%}'
      + '@keyframes flash{0%,100%{box-shadow:0 0 0 0 rgba(143,211,255,0)}50%{box-shadow:0 0 8px 2px rgba(143,211,255,.7)}}'
      + '</style><div class="stage"><canvas></canvas><img class="preview" alt=""><div class="drafted"></div><div class="modal"><div class="panel"><h3><span></span><button>✕</button></h3><div class="about"></div><div class="grid"></div></div></div><div class="menu"></div></div><div class="bar"></div>';
    this.stage = root.querySelector('.stage');
    this.menu = root.querySelector('.menu');
    this.bar = root.querySelector('.bar');
    this.modal = root.querySelector('.modal');
    this.modal.addEventListener('click', e => { if (e.target === this.modal || e.target.tagName === 'BUTTON') this.modal.style.display = 'none'; });
    this.canvas = root.querySelector('canvas');
    this.preview = root.querySelector('img.preview');
    this.drafted = root.querySelector('.drafted');
    this._state = null;
    this._view = 0;
    this._flip = false;
    this._upright = false;
    this.cardTurn = false;
    this.dpr = 1;
    this.hits = [];
    this.zones = [];
    this.images = new Map();
    this._pictures = {};
    this._drafts = {};
    this._players = [];
    this.pending = false;
    this.resizer = new ResizeObserver(() => this.draw());
    this._prompt = null;
    this._notice = '';
    this.byCard = new Map();
    this.loose = [];
    this.edgeChoices = [];
    this.busy = false;
    this.down = null;
    this.ghost = null;
    this.ctx = { zone: '', seat: -1 };
    this.edgeHit = null;
    this.cam = { x: 0, y: 0, k: 1 }; // the viewport: the table is drawn scaled by k and moved by (x, y)
    this.drag = null;
    this.small = window.matchMedia(SMALL);
    this.onSmall = () => { this.home(); this.draw(); };
    this._fills = false;
    this._seatBySeat = true;
    this.finger = null; // the finger on the table; `done`: what it began is over
    this.pinch = null;
    this.lastTap = 0;
    this.canvas.addEventListener('touchstart', e => this.touchStart(e), { passive: false });
    this.canvas.addEventListener('touchmove', e => this.touchMove(e), { passive: false });
    this.canvas.addEventListener('touchend', e => this.touchEnd(e), { passive: false });
    this.canvas.addEventListener('touchcancel', () => this.letGo());
    this.canvas.style.cursor = 'grab';
    this.canvas.addEventListener('mousemove', e => this.move(e));
    this.canvas.addEventListener('mousedown', e => this.press(e));
    this.onUp = ev => this.release(ev);
    this.canvas.addEventListener('wheel', e => this.wheel(e), { passive: false });
    this.canvas.addEventListener('dblclick', e => this.dbl(e));
    this.canvas.addEventListener('mouseleave', () => { this.hidePreview(); });
  }

  connectedCallback() { this.resizer.observe(this.stage); window.addEventListener('mouseup', this.onUp); this.small.addEventListener('change', this.onSmall); this.draw(); }
  disconnectedCallback() { this.resizer.disconnect(); this.clearTimer(); this.stopFlash(); window.removeEventListener('mouseup', this.onUp); this.small.removeEventListener('change', this.onSmall); this.letGo(); }

  set state(json) {
    this._state = json ? JSON.parse(json) : null;
    this.draw();
  }
  set viewSeat(v) {
    const seat = Number.isInteger(v) ? v : 0;
    this.reveal ||= seat !== this._view;
    this._view = seat;
    this.draw();
  }
  // `flip`: every seat keeps its place around the table but is drawn upright, facing the viewer
  set flip(v) {
    this._flip = !!v;
    this.draw();
  }
  // `upright`: the seats are laid out upright, each in its place around the table, not turned toward its Methuselah
  set upright(v) {
    this._upright = !!v;
    this.draw();
  }
  // `fills`: the table is the page, so on a small window a finger moves it and not the page
  set fills(v) {
    this._fills = !!v;
    this.home();
    this.draw();
  }
  get fills() { return this._fills; }
  // `seatBySeat`: on a small window that the table fills, the seats lie one by one
  set seatBySeat(v) {
    this._seatBySeat = !!v;
    this.home();
    this.draw();
  }
  get seatBySeat() { return this._seatBySeat; }
  get upright() { return this._upright; }
  get flip() { return this._flip; }
  get viewSeat() { return this._view; }
  get state() { return this._state ? JSON.stringify(this._state) : null; }

  // the names of the computer players, by seat
  set drafts(json) { this._drafts = json ? JSON.parse(json) : {}; this.hidePreview(); }
  get drafts() { return JSON.stringify(this._drafts); }

  set players(json) {
    this._players = json ? JSON.parse(json) : [];
    this.draw();
  }

  // where the images are of cards that have none under their number: {id: address}
  set pictures(json) {
    this._pictures = json ? JSON.parse(json) : {};
    this.images.clear();
    this.draw();
  }
  address(id) {
    return new URL(this._pictures[id] || `card-image/${id}.jpg`, document.baseURI).href;
  }

  // the card's image: null until it has loaded (then the table is drawn again), false when there is none
  image(id) {
    if (!id) return false;
    let e = this.images.get(id);
    if (!e) {
      e = { img: new Image(), ok: null };
      e.img.onload = () => { e.ok = true; this.redraw(); };
      e.img.onerror = () => { e.ok = false; };
      e.img.src = this.address(id);
      this.images.set(id, e);
    }
    return e.ok ? e.img : e.ok;
  }

  redraw() {
    if (this.pending) return;
    this.pending = true;
    requestAnimationFrame(() => { this.pending = false; this.draw(); });
  }

  // the pointer in the canvas's own pixels (before the camera)
  pointer(ev) {
    const r = this.canvas.getBoundingClientRect();
    return { x: ev.clientX - r.left, y: ev.clientY - r.top };
  }

  // the card (or the Edge) under a point; the last drawn is on top
  hitAt(x, y) {
    // the action's strip floats above the table, in canvas pixels
    for (let i = (this.stackHits || []).length - 1; i >= 0; i--) {
      const c = this.stackHits[i];
      if (x >= c.x && x <= c.x + c.w && y >= c.y && y <= c.y + c.h) return { ...c, zone: 'stack', back: false };
    }
    let hit = null;
    for (const c of this.hits) {
      const p = c.inv.transformPoint(new DOMPoint(x * this.dpr, y * this.dpr)); // into the card's own frame
      if (p.x >= c.x && p.x <= c.x + c.w && p.y >= c.y && p.y <= c.y + c.h) hit = c;
    }
    return hit;
  }

  edgeAt(x, y) {
    const e = this.edgeHit;
    if (!e || !this.edgeChoices.length) return false;
    const p = e.inv.transformPoint(new DOMPoint(x * this.dpr, y * this.dpr));
    return p.x >= e.x && p.x <= e.x + e.w && p.y >= e.y && p.y <= e.y + e.h;
  }

  // what a point on the table would do when clicked: the options of the card there (or the Edge)
  optionsAt(x, y, hit) {
    if (this.busy) return null;
    if (this.edgeAt(x, y)) return { title: 'The Edge', entries: this.edgeChoices.map(c => ({ c, text: c.label })) };
    if (hit && hit.iid >= 0 && this.byCard.has(hit.iid)) return { title: hit.name, entries: this.byCard.get(hit.iid), iid: hit.iid, zone: hit.zone };
    return null;
  }

  press(ev) {
    if (ev.button !== 0) return;
    const { x, y } = this.pointer(ev);
    this.closeMenu();
    const hit = this.hitAt(x, y);
    if (hit && hit.kind === 'toggle') { this._stackOpen = this._stackOpen === false; this.draw(); return; }
    const opts = this.optionsAt(x, y, hit);
    this.down = { x, y, cx: ev.clientX, cy: ev.clientY, hit, opts, moved: false };
    this.hidePreview();
    if (opts && opts.zone === 'hand') return; // a hand card with options is dragged to play it, not the table
    this.drag = { x: ev.clientX, y: ev.clientY };
    this.canvas.style.cursor = 'grabbing';
  }

  release(ev) {
    const down = this.down;
    this.drag = null;
    this.down = null;
    this.canvas.style.cursor = 'grab';
    if (!down) return;
    if (this.ghost) {
      const at = ev ? this.pointer(ev) : down;
      this.ghost = null;
      const over = this.hitAt(at.x, at.y);
      if (!over || over.zone !== 'hand') this.use(down.opts, at.x, at.y, true); // dropped on the table: play it
      this.draw();
      return;
    }
    if (!down.moved && down.opts) this.use(down.opts, down.x, down.y, false);
  }

  // use a card's options: the only one at once when dropped, else a menu where the pointer is
  use(opts, x, y, dropped) {
    const entries = opts.entries.filter(e => e);
    if (dropped && entries.length === 1) { this.answer(entries[0].c.id); return; }
    this.openMenu(opts.title, entries, x, y);
  }

  move(ev) {
    const d = this.down;
    if (d && !d.moved && Math.hypot(ev.clientX - d.cx, ev.clientY - d.cy) > 5) d.moved = true;
    if (d && d.moved && d.opts && d.opts.zone === 'hand') {
      const p = this.pointer(ev);
      this.ghost = { x: p.x, y: p.y, hit: d.hit };
      this.hidePreview();
      this.redraw();
      return;
    }
    if (!this.drag) { this.hover(ev); return; }
    this.cam.x += ev.clientX - this.drag.x;
    this.cam.y += ev.clientY - this.drag.y;
    this.drag.x = ev.clientX;
    this.drag.y = ev.clientY;
    this.redraw();
  }

  // zoom around the pointer, so the point under it stays put
  wheel(ev) {
    ev.preventDefault();
    const r = this.canvas.getBoundingClientRect();
    const x = ev.clientX - r.left, y = ev.clientY - r.top;
    const k = Math.min(8, Math.max(0.2, this.cam.k * Math.exp(-ev.deltaY * (ev.deltaMode === 1 ? 0.05 : 0.0015))));
    const f = k / this.cam.k;
    this.cam.x = x - (x - this.cam.x) * f;
    this.cam.y = y - (y - this.cam.y) * f;
    this.cam.k = k;
    this.hidePreview();
    this.redraw();
  }

  // double click: a graveyard opens its cards in a panel, anywhere else the view is reset
  dbl(ev) {
    const { x, y } = this.pointer(ev);
    const pile = this.pileAt(x, y);
    if (pile) { this.openPile(pile); return; }
    this.home();
    this.draw();
  }

  // the graveyard under a point
  pileAt(x, y) {
    return this.zones.find(z => {
      const p = z.inv.transformPoint(new DOMPoint(x * this.dpr, y * this.dpr));
      return p.x >= z.x && p.x <= z.x + z.w && p.y >= z.y && p.y <= z.y + z.h;
    });
  }

  // `whole`: over the whole window, for a finger; else over the table
  openPile(z, whole) {
    this.openModal(`${z.title} (${z.list.length})`, '', whole, z.list.map(c => {
      const im = document.createElement('img');
      im.alt = c.name; im.title = c.name;
      im.src = this.address(c.id);
      if (whole) im.addEventListener('click', () => im.classList.toggle('large'));
      return im;
    }));
  }

  // what the card's draft effect says, in a game with draft effects
  draftOf(id) { return this._drafts[id] ? 'Draft effect: ' + this._drafts[id] : ''; }

  hidePreview() { this.preview.style.display = 'none'; this.drafted.style.display = 'none'; }

  // a card large, with what is on it and how it stands
  openCard(hit) {
    let card = null;
    const look = list => { for (const c of list || []) { if (c.iid === hit.iid) card = c; look(c.attached); } };
    for (const s of this._state ? this._state.seats : []) for (const list of [s.inPlay, s.ready, s.uncontrolled, s.torpor, s.hand]) look(list);
    const about = [];
    if (card) {
      if (card.counters) about.push(`${card.counters} ${LIFE.has(card.kind) ? 'life' : card.kind === 'vampire' ? 'blood' : card.counters === 1 ? 'counter' : 'counters'}`);
      if (card.locked) about.push('locked');
      if ((card.attached || []).length) about.push('with ' + card.attached.map(c => c.back ? 'a card face down' : c.name).join(', '));
    }
    const says = [about.join(' \u00b7 '), this.draftOf(hit.id)].filter(s => s).join('\n');
    const shown = [];
    if (hit.id && this.image(hit.id) !== false) {
      const im = document.createElement('img');
      im.alt = hit.name;
      im.className = 'large';
      im.src = this.address(hit.id);
      shown.push(im);
    }
    this.openModal(hit.name, says, true, shown);
    this.modal.querySelector('.panel').classList.add('one');
  }

  openModal(title, about, whole, shown) {
    this.modal.querySelector('h3 span').textContent = title;
    this.modal.querySelector('.about').textContent = about;
    this.modal.querySelector('.about').style.display = about ? '' : 'none';
    this.modal.querySelector('.grid').replaceChildren(...shown);
    this.modal.querySelector('.panel').classList.remove('one');
    this.modal.classList.toggle('whole', !!whole);
    this.modal.style.display = 'flex';
  }

  // ---- fingers ------------------------------------------------------------------------------------------------------

  // whether the page can't be moved with a finger on the table
  get whole() { return this._fills && this.small.matches; }
  get listed() { return this.whole && this._seatBySeat; }

  // back to the whole table, or to the seat that is looked at
  home() {
    this.cam = { x: 0, y: 0, k: 1 };
    this.reveal = true;
    this.canvas.style.touchAction = this.whole ? 'none' : 'pan-x pan-y';
  }

  letGo() {
    if (this.finger) clearTimeout(this.finger.held);
    this.finger = null;
    this.pinch = null;
    this.down = null;
    this.drag = null;
    if (this.ghost) { this.ghost = null; this.redraw(); }
  }

  touchStart(ev) {
    if (ev.touches.length > 1) {
      ev.preventDefault();
      this.letGo();
      this.finger = { done: true };
      const a = this.pointer(ev.touches[0]), b = this.pointer(ev.touches[1]);
      this.pinch = { d: Math.hypot(a.x - b.x, a.y - b.y) || 1, x: (a.x + b.x) / 2, y: (a.y + b.y) / 2, cam: { ...this.cam } };
      return;
    }
    const t = ev.touches[0];
    const at = this.pointer(t);
    const hit = this.hitAt(at.x, at.y);
    const finger = { x: t.clientX, y: t.clientY, moved: false, done: this.menuOpen || !!hit && hit.kind === 'toggle' };
    this.down = null;
    this.press({ button: 0, clientX: t.clientX, clientY: t.clientY });
    this.finger = finger;
    if (!finger.done && hit && !hit.back) {
      finger.held = setTimeout(() => {
        this.down = null;
        this.drag = null;
        finger.done = true;
        this.openCard(hit);
      }, HOLD_MS);
    }
  }

  touchMove(ev) {
    if (this.pinch && ev.touches.length > 1) {
      ev.preventDefault();
      const a = this.pointer(ev.touches[0]), b = this.pointer(ev.touches[1]), p = this.pinch;
      const k = Math.min(8, Math.max(this.whole ? 1 : 0.5, p.cam.k * Math.hypot(a.x - b.x, a.y - b.y) / p.d));
      const f = k / p.cam.k;
      this.cam = { k, x: (a.x + b.x) / 2 - (p.x - p.cam.x) * f, y: (a.y + b.y) / 2 - (p.y - p.cam.y) * f };
      this.redraw();
      return;
    }
    const f = this.finger, t = ev.touches[0];
    if (!f) return;
    if (f.done) { ev.preventDefault(); return; }
    if (!f.moved && Math.hypot(t.clientX - f.x, t.clientY - f.y) <= 8) return;
    f.moved = true;
    clearTimeout(f.held);
    const card = this.down && this.down.opts && this.down.opts.zone === 'hand';
    if (!card && !this.whole && this.cam.k === 1) { this.letGo(); return; } // the page scrolls
    ev.preventDefault();
    this.move({ clientX: t.clientX, clientY: t.clientY });
  }

  touchEnd(ev) {
    const f = this.finger;
    if (!f) return;
    if (ev.cancelable) ev.preventDefault(); // no click of a mouse comes after it
    if (ev.touches.length) return;
    clearTimeout(f.held);
    const t = ev.changedTouches[0];
    const options = this.down && this.down.opts;
    this.pinch = null;
    this.finger = null;
    this.release({ clientX: t.clientX, clientY: t.clientY });
    if (f.done || f.moved || options) return;
    const { x, y } = this.pointer(t);
    const pile = this.pileAt(x, y);
    const hit = this.hitAt(x, y);
    if (pile && pile.list.length > 1) this.openPile(pile, true);
    else if (hit && !hit.back) this.openCard(hit);
    else if (ev.timeStamp - this.lastTap < 350) { // twice beside the cards: near, and back
      if (this.cam.k > 1) this.home(); else this.cam = { k: 2, x: this.cam.x * 2 - x, y: this.cam.y * 2 - y };
      this.draw();
    } else this.lastTap = ev.timeStamp;
  }

  // the table can't be moved out of the window that it fills
  keepIn(w, h, wide, high) {
    const c = this.cam;
    c.k = Math.max(1, c.k);
    c.x = Math.max(Math.min(0, w - wide * c.k), Math.min(0, c.x));
    c.y = Math.max(Math.min(0, h - high * c.k), Math.min(0, c.y));
  }

  hover(ev) {
    const r = this.canvas.getBoundingClientRect();
    const x = ev.clientX - r.left, y = ev.clientY - r.top;
    const hit = this.hitAt(x, y);
    this.canvas.style.cursor = hit && hit.kind === 'toggle' || this.optionsAt(x, y, hit) ? 'pointer' : 'grab';
    const img = hit && !hit.back ? this.image(hit.id) : null;
    if (!img) { this.hidePreview(); return; }
    if (this.preview.dataset.id !== String(hit.id)) {
      this.preview.src = img.src;
      this.preview.dataset.id = String(hit.id);
    }
    const says = this.draftOf(hit.id);
    this.drafted.textContent = says;
    this.drafted.style.display = says ? 'block' : 'none';
    const extra = says ? this.drafted.offsetHeight + 6 : 0;
    const pw = 240, ph = 240 * 1.4;
    let px = x + 18, py = y - ph / 2;
    if (px + pw > r.width) px = x - pw - 18;
    py = Math.max(4, Math.min(r.height - ph - extra - 4, py));
    this.preview.style.left = `${Math.max(4, px)}px`;
    this.preview.style.top = `${py}px`;
    this.preview.style.display = 'block';
    this.drafted.style.left = this.preview.style.left;
    this.drafted.style.top = `${py + ph + 6}px`;
  }

  // ---- playing: the prompt, the options on the cards, the bar, the timer ------------------------------------------

  set prompt(json) {
    this.clearTimer();
    this.closeMenu();
    this._prompt = json ? JSON.parse(json) : null;
    this.busy = false;
    this.byCard = new Map();
    this.loose = [];
    this.edgeChoices = [];
    const viewerHoldsEdge = this._state && this._state.edge === this._view;
    for (const c of (this._prompt ? this._prompt.choices : [])) {
      if (c.anchor === 'edge' && viewerHoldsEdge) this.edgeChoices.push(c);
      else if (!c.cards.length) this.loose.push(c);
      else {
        for (const iid of c.cards) {
          if (!this.byCard.has(iid)) this.byCard.set(iid, []);
          this.byCard.get(iid).push({ c, text: c.texts[iid] || c.label });
        }
      }
    }
    this.renderBar();
    this.startTimer();
    if (this._prompt && this._prompt.mode === 'window') this.startFlash(); else this.stopFlash();
    this.draw();
  }
  get prompt() { return this._prompt ? JSON.stringify(this._prompt) : null; }

  set notice(text) { this._notice = text || ''; this.renderBar(); }

  // the game is told what the player chose; until it answers with the next question nothing else can be chosen
  answer(id) {
    const p = this._prompt;
    if (!p || this.busy) return;
    this.busy = true;
    this.clearTimer();
    this.closeMenu();
    this.dispatchEvent(new CustomEvent('vtes-answer', { detail: { id, seq: p.seq } }));
    this.renderBar();
    setTimeout(() => { if (this.busy && this._prompt === p) { this.busy = false; this.renderBar(); this.startTimer(); } }, 2500);
  }

  // decline: the pass of the question (next phase, no block, done)
  passNow() {
    const p = this._prompt;
    if (p && p.passId) this.answer(p.passId);
  }

  renderBar() {
    const p = this._prompt, bar = this.bar;
    bar.textContent = '';
    if (!p) { bar.classList.remove('on'); return; }
    bar.classList.add('on');
    const tags = { mandatory: 'Required', turn: 'Your move', decision: 'Decide', window: 'Optional' };
    const msg = document.createElement('div');
    msg.className = 'msg';
    const tag = document.createElement('span');
    tag.className = 'tag ' + p.mode;
    tag.textContent = tags[p.mode] || p.mode;
    msg.append(tag, document.createTextNode(p.text));
    if (this._notice) {
      const n = document.createElement('span');
      n.className = 'notice';
      n.textContent = ' — ' + this._notice;
      msg.append(n);
    }
    bar.append(msg);
    const button = (c, label) => {
      const b = document.createElement('button');
      b.textContent = label;
      b.disabled = this.busy;
      b.addEventListener('click', () => this.answer(c));
      return b;
    };
    for (const c of this.loose) bar.append(button(c.id, c.label + (c.later ? ' ▸ ' + c.phase : '')));
    const cardChoices = p.choices.filter(c => !this.loose.includes(c));
    if (cardChoices.length) {
      const all = document.createElement('button');
      all.textContent = `All options (${cardChoices.length})`;
      all.title = 'Every option as a list, besides the cards';
      all.addEventListener('click', ev => {
        const r = this.stage.getBoundingClientRect();
        const br = ev.currentTarget.getBoundingClientRect();
        this.openMenu('All options', cardChoices.map(c => ({ c, text: c.label + (c.later ? ' ▸ ' + c.phase : '') })),
          Math.max(4, br.left - r.left), Math.max(4, r.height - 8), true);
        ev.stopPropagation();
      });
      bar.append(all);
    }
    if (p.passId) {
      const b = button(p.passId, p.mode === 'turn' ? 'Next phase ▶' : p.passLabel.charAt(0).toUpperCase() + p.passLabel.slice(1));
      b.className = 'pass' + (p.mode === 'window' ? ' flash' : '');
      b.title = 'N';
      bar.append(b);
    }
    if (p.mode === 'window' && p.graceMs > 0 && !this.busy) {
      const t = document.createElement('div');
      t.className = 'timer';
      bar.append(t);
      this.timerEl = t;
    } else this.timerEl = null;
  }

  // a window the game does not wait for: passes for the player when the time is up (not while a menu is open or a card dragged)
  startTimer() {
    // one countdown at a time: a prompt sent again (a changed setting) or a retry must not leave the old one running,
    // which would pass the next windows at once
    this.clearTimer();
    const p = this._prompt;
    if (!p || p.mode !== 'window' || !(p.graceMs > 0) || !p.passId) return;
    this.deadline = performance.now() + p.graceMs;
    this.timerId = setInterval(() => {
      if (this._prompt !== p) { this.clearTimer(); return; } // that question is gone: never pass another one
      if (this.menuOpen || this.ghost || this.modal.style.display === 'flex') { this.deadline += 100; return; }
      const left = this.deadline - performance.now();
      if (this.timerEl) this.timerEl.style.width = Math.max(0, 100 * left / p.graceMs) + '%';
      if (left <= 0) { this.clearTimer(); this.passNow(); }
    }, 100);
  }

  clearTimer() {
    if (this.timerId) clearInterval(this.timerId);
    this.timerId = null;
  }

  // the light flashing of optional options needs the table drawn again and again
  startFlash() {
    if (!this.flashId) this.flashId = setInterval(() => this.draw(), 100);
  }

  stopFlash() {
    if (this.flashId) clearInterval(this.flashId);
    this.flashId = null;
  }

  openMenu(title, entries, x, y, fromBottom) {
    const m = this.menu;
    m.textContent = '';
    const head = document.createElement('div');
    head.className = 'head';
    head.textContent = title;
    m.append(head);
    for (const e of entries) {
      const b = document.createElement('button');
      b.textContent = e.text;
      if (e.c.later) { b.className = 'later'; b.title = 'Passes the rest of this phase first (' + e.c.phase + ')'; }
      b.addEventListener('click', ev => { ev.stopPropagation(); this.answer(e.c.id); });
      m.append(b);
    }
    m.style.display = 'block';
    this.menuOpen = true;
    const w = this.stage.clientWidth, h = this.stage.clientHeight;
    const mw = m.offsetWidth, mh = m.offsetHeight;
    m.style.left = Math.max(4, Math.min(w - mw - 4, x + 6)) + 'px';
    m.style.top = Math.max(4, Math.min(h - mh - 4, fromBottom ? y - mh : y + 6)) + 'px';
  }

  closeMenu() {
    this.menu.style.display = 'none';
    this.menuOpen = false;
  }

  // the highlight of a card with options, and the first of them written on it
  glow(g, x, y, w, h, r, entries, band) {
    const p = this._prompt;
    const now = entries.filter(e => !e.c.later);
    const laterOnly = !now.length;
    let color = '#ffd27a', lw = 3, alpha = 1;
    if (p.mode === 'mandatory') { color = '#ff8a1f'; lw = 4; }
    else if (p.mode === 'window') { color = '#8fd3ff'; lw = 3; alpha = 0.3 + 0.6 * (0.5 + 0.5 * Math.sin(performance.now() / 450)); }
    g.save();
    g.globalAlpha = laterOnly ? 0.75 : alpha;
    g.strokeStyle = color;
    g.lineWidth = laterOnly ? 2 : lw;
    if (laterOnly) g.setLineDash([6, 4]);
    else { g.shadowColor = color; g.shadowBlur = 10; }
    roundRect(g, x, y, w, h, r);
    g.stroke();
    g.restore();
    if (band || w < 30) return;
    const first = (now[0] || entries[0]).text + (entries.length > 1 ? `  +${entries.length - 1}` : '');
    const fs = Math.max(8, Math.min(13, w / 7));
    g.save();
    roundRect(g, x, y, w, h, r);
    g.clip();
    g.fillStyle = 'rgba(0,0,0,0.78)';
    g.fillRect(x, y + h - fs - 8, w, fs + 8);
    g.globalAlpha = laterOnly ? 0.8 : 1;
    text(g, first, x + w / 2, y + h - (fs + 8) / 2, fs, color, 'center', 'bold', w - 6);
    g.restore();
  }

  draw() {
    this.hits = [];
    this.zones = [];
    this.plates = {};
    this.regions = {};
    this.stackHits = [];
    this.edgeHit = null;
    const w = this.stage.clientWidth, h = this.stage.clientHeight;
    if (!w || !h) return;
    const dpr = window.devicePixelRatio || 1;
    this.dpr = dpr;
    if (this.whole && this.size && this.size.w !== w) this.home(); // turned: the old place says nothing
    this.size = { w, h };
    this.canvas.width = Math.round(w * dpr);
    this.canvas.height = Math.round(h * dpr);
    const g = this.canvas.getContext('2d');
    g.setTransform(dpr, 0, 0, dpr, 0, 0);
    g.fillStyle = '#16351f';
    g.fillRect(0, 0, w, h);
    const s = this._state;
    if (!s) {
      text(g, 'Choose the decks and a seed, then press Play.', w / 2, h / 2, 16, '#cfd8cf', 'center', 'normal', w - 20);
      return;
    }
    if (this.listed) {
      this.drawList(g, s, w, h);
      return;
    }
    if (this.whole) this.keepIn(w, h, w, h);
    g.save();
    g.translate(this.cam.x, this.cam.y);
    g.scale(this.cam.k, this.cam.k);
    const seats = s.seats;
    const n = seats.length;
    const view = Math.min(Math.max(0, this._view), n - 1);
    const cx = w / 2, cy = h / 2;
    const band = 44;
    // the size of one seat, and how far its outer edge is from the middle
    let sw, sh, out;
    if (n <= 2) {
      sw = w; sh = (h - band) / 2; out = h / 2;
    } else {
      out = Math.min(w, h) / 2 - 2;
      sh = out * (n === 3 ? 0.56 : n === 4 ? 0.5 : 0.48);
      sw = Math.min(1.7 * out, 1.92 * out * Math.tan(Math.PI / n));
      if (n === 4) sw = Math.min(sw, 2 * (out - sh));
      sw = Math.min(sw, w - 4);
    }
    for (let r = 0; r < n; r++) {
      const p = seats[(view + r) % n];
      const ang = 2 * Math.PI * r / n; // r = 0 is at the bottom, then clockwise, as the seats are numbered
      g.save();
      this.cardTurn = this._flip && !this._upright && Math.cos(ang) < -1e-6; // the seats facing away: their cards turned
      if (this._upright) {
        // upright, centred where the turned seat would be, narrower at the sides so the seats don't overlap
        const side = Math.abs(Math.sin(ang)) > 0.3;
        const fw = side ? Math.min(sw, w / 2 - 4) : sw;
        const d = out - sh / 2;
        const px = Math.min(Math.max(cx - d * Math.sin(ang), fw / 2 + 2), w - fw / 2 - 2);
        g.translate(px - fw / 2, cy + d * Math.cos(ang) - sh / 2);
        this.drawSeat(g, s, p, sh, fw);
      } else {
        g.translate(cx, cy);
        g.rotate(ang);
        g.translate(-sw / 2, out - sh);
        this.drawSeat(g, s, p, sh, sw);
      }
      g.restore();
    }
    // the middle: turn, phase, the action running
    const turnName = seats[s.turnPlayer] ? seats[s.turnPlayer].name : '?';
    let line = `Turn ${s.turn} · ${turnName} · ${s.phase} phase`;
    if (s.over) line += ' · game over';
    if (n <= 2) {
      g.fillStyle = 'rgba(0,0,0,0.35)';
      g.fillRect(0, cy - band / 2, w, band);
      text(g, line, 12, cy, 15, '#f2e6c9', 'left', 'bold');
      if (s.action) text(g, s.action, w - 12, cy, 14, '#ffd27a', 'right');
    } else {
      const inner = Math.max(80, 2 * (out - sh) - 16);
      // whose turn it is on a line of its own: a deck's name is long, the middle narrow
      const rows = [[turnName, 13, '#f2e6c9', 'bold'], [line.replace(` · ${turnName}`, ''), 12, '#f2e6c9', 'normal']];
      if (s.action) rows.push([s.action, 12, '#ffd27a', 'normal']);
      const lh = 18, bh = rows.length * lh + 10;
      g.fillStyle = 'rgba(0,0,0,0.35)';
      roundRect(g, cx - inner / 2, cy - bh / 2, inner, bh, 6);
      g.fill();
      rows.forEach(([t, size, color, weight], i) => {
        g.save();
        g.beginPath();
        g.rect(cx - inner / 2, cy - bh / 2, inner, bh);
        g.clip();
        text(g, t, cx, cy - bh / 2 + 5 + lh * (i + 0.5), size, color, 'center', weight, inner - 12);
        g.restore();
      });
    }
    g.restore();
    if (s.stack) this.drawStack(g, s, s.stack, w, h, 0);
    if (this.ghost) {
      const gh = this.ghost, id = gh.hit && gh.hit.id, img = id ? this.image(id) : null;
      const gw = 78, gH = 109;
      g.save();
      g.globalAlpha = 0.85;
      if (img) g.drawImage(img, gh.x - gw / 2, gh.y - gH / 2, gw, gH);
      else { g.fillStyle = '#3a3a3a'; g.fillRect(gh.x - gw / 2, gh.y - gH / 2, gw, gH); }
      g.strokeStyle = '#ffd27a';
      g.lineWidth = 2;
      g.strokeRect(gh.x - gw / 2, gh.y - gH / 2, gw, gH);
      g.restore();
    }
  }

  // the seats one by one, in their order: under each other on a window that is higher than wide (two beside each other on a
  // tablet), beside each other on a low one. The turn is on a line that stays over them.
  drawList(g, s, w, h) {
    const n = s.seats.length, gap = 6;
    const row = w > h;
    const columns = row ? n : w >= 600 ? 2 : 1;
    const sh = row ? h - LINE - 2 * gap : ((w - gap) / columns - gap) * SEAT / LISTED;
    const sw = sh * LISTED / SEAT;
    const at = i => ({ x: gap + (i % columns) * (sw + gap), y: LINE + gap + Math.floor(i / columns) * (sh + gap) });
    const wide = columns * (sw + gap) + gap, high = LINE + gap + Math.ceil(n / columns) * (sh + gap);
    const c = this.cam;
    if (this.reveal && !this.finger) {
      const p = at(Math.min(Math.max(0, this._view), n - 1));
      // as little as it takes to have the whole seat in the window
      if (sw * c.k > w - gap || p.x * c.k + c.x < 0) c.x = (gap - p.x) * c.k; else c.x = Math.min(c.x, w - (p.x + sw + gap) * c.k);
      if (sh * c.k > h - LINE - gap || p.y * c.k + c.y < LINE) c.y = LINE + gap - p.y * c.k; else c.y = Math.min(c.y, h - (p.y + sh + gap) * c.k);
      this.reveal = false;
    }
    this.keepIn(w, h, wide, high);
    this.cardTurn = false;
    this.large = true;
    g.save();
    g.translate(c.x, c.y);
    g.scale(c.k, c.k);
    s.seats.forEach((p, i) => {
      const { x, y } = at(i);
      g.save();
      g.translate(x, y);
      g.fillStyle = 'rgba(0,0,0,0.18)';
      roundRect(g, 0, 0, sw, sh, 4);
      g.fill();
      this.drawSeat(g, s, p, sh, sw);
      g.restore();
    });
    g.restore();
    this.large = false;
    if (s.stack) this.drawStack(g, s, s.stack, w, h, LINE);
    g.fillStyle = '#0d2214';
    g.fillRect(0, 0, w, LINE);
    const turn = s.seats[s.turnPlayer] ? s.seats[s.turnPlayer].name : '?';
    text(g, `Turn ${s.turn} \u00b7 ${s.phase}${s.over ? ' \u00b7 game over' : ''} \u00b7 ${turn}`, 8, s.action ? 12 : LINE / 2, 13, '#f2e6c9', 'left', 'bold', w - 16);
    if (s.action) text(g, s.action, 8, 29, 12, '#ffd27a', 'left', 'normal', w - 16);
  }

  // one Methuselah's half, top to bottom: the cards in play (masters, locations...); the minions (ready region); the
  // uncontrolled region and torpor; the hand, narrow and overlapped; a line with the Methuselah.
  // The seat is laid out at a fixed height (VH) and scaled to the space it has, so the rows keep their proportions
  // however short or wide the space is, and the cards get the room a row of that height gives them.
  drawSeat(g, s, p, hh, w) {
    const VH = SEAT;
    const f = hh / VH;
    // the seat is only as wide as its cards need (at least BASE units), up to the space there is
    const wl = Math.min(w / f, Math.max(this.large ? LISTED : BASE, this.seatNeed(p, VH)));
    g.save();
    g.translate((w - wl * f) / 2, 0);
    g.scale(f, f);
    this.layoutSeat(g, s, p, VH, wl);
    g.restore();
  }

  // the width (in seat units) at which no row has to shrink its cards
  seatNeed(p, hh) {
    const avail = hh - 22;
    const rowH = sh => avail * sh - 20;
    const need = (list, bh) => list && list.length ? cardsWidth(list, bh) + 8 : 0;
    const bw = Math.max(need(p.inPlay, rowH(0.2)), need(p.ready, rowH(0.36)),
      need(p.uncontrolled, rowH(0.2)) / SPLIT[0], need(p.torpor, rowH(0.2)) / SPLIT[1],
      need(p.hand, rowH(0.24)) * 0.7 / SPLIT[3]);
    return bw + 16;
  }

  layoutSeat(g, s, p, hh, w) {
    const y0 = 0;
    const pad = 8;
    const infoH = this.large ? 32 : 22;
    const avail = hh - infoH;
    const shares = [0.2, 0.36, 0.2, 0.24];
    const ys = [];
    let yy = y0;
    for (const sh of shares) { ys.push(yy); yy += avail * sh; }
    const hs = shares.map(sh => avail * sh);
    const infoY = y0 + hh - infoH;

    if (s.turnPlayer === p.seat && !s.over) {
      g.strokeStyle = 'rgba(255,210,122,0.55)';
      g.lineWidth = 3;
      g.strokeRect(2, y0 + 2, w - 4, hh - 4);
    }
    if (p.ousted) {
      g.fillStyle = 'rgba(0,0,0,0.45)';
      g.fillRect(0, y0, w, hh);
    }

    const bw = w - 2 * pad;
    const row = (i, name, list, x, width) => {
      this.ctx = { zone: name.toLowerCase(), seat: p.seat };
      label(g, name + (list.length ? ` (${list.length})` : ''), x, ys[i] + 2, this.large);
      this.cards(g, list, x, ys[i] + 16, width - 8, hs[i] - 20);
    };
    row(0, 'In play', p.inPlay, pad, bw);
    row(1, 'Ready', p.ready, pad, bw);
    const ux = pad, tx = pad + bw * SPLIT[0], gx = tx + bw * SPLIT[1];
    row(2, 'Uncontrolled', p.uncontrolled, ux, bw * SPLIT[0]);
    row(2, 'Torpor', p.torpor, tx, bw * SPLIT[1]);
    // the graveyard: the ash heap, only its top card shown; a double click opens all of it
    const ash = p.ash || [];
    this.ctx = { zone: 'ash', seat: p.seat };
    label(g, 'Graveyard' + (ash.length ? ` (${ash.length})` : ''), gx, ys[2] + 2, this.large);
    const gh = hs[2] - 20;
    if (ash.length) this.cards(g, [ash[ash.length - 1]], gx, ys[2] + 16, bw * SPLIT[2] - 8, gh);
    else { g.strokeStyle = 'rgba(255,255,255,0.15)'; g.strokeRect(gx, ys[2] + 16, gh * 0.72, gh); }
    this.zones.push({ x: gx, y: ys[2] + 16, w: Math.max(gh * 0.72, 20), h: gh, list: ash, title: p.name + ': graveyard', inv: g.getTransform().inverse() });
    g.fillStyle = 'rgba(255,255,255,0.08)';
    g.fillRect(tx - 4, ys[2] + 4, 1, hs[2] - 8);
    g.fillRect(gx - 4, ys[2] + 4, 1, hs[2] - 8);
    row(3, 'Hand', p.hand, pad, bw * SPLIT[3]);

    // the Methuselah
    this.plates[p.seat] = { m: g.getTransform(), x: 0, y: infoY, w, h: infoH };
    this.regions[p.seat + ':uncontrolled'] = { m: g.getTransform(), x: ux, y: ys[2] + 16, w: bw * SPLIT[0], h: hs[2] - 20 };
    this.regions[p.seat + ':hand'] = { m: g.getTransform(), x: pad, y: ys[3] + 16, w: bw * SPLIT[3], h: hs[3] - 20 };
    g.fillStyle = 'rgba(0,0,0,0.3)';
    g.fillRect(0, infoY, w, infoH);
    if (this.large) { // the seats one by one: small, so what counts is written large
      let left = pad;
      if (s.edge === p.seat) { badge(g, 'EDGE', left, infoY + 7, '#c9302c'); left += 52; }
      const stands = `${p.ousted ? 'OUSTED  ' : ''}pool ${p.pool} \u00b7 VP ${p.vp} \u00b7 library ${p.library} \u00b7 crypt ${p.crypt}`;
      const room = measure(g, stands, 17, 'bold');
      text(g, stands, w - pad, infoY + infoH / 2, 17, '#ffd27a', 'right', 'bold');
      text(g, cut(g, `${p.name}${this._players[p.seat] ? ' \u00b7 ' + this._players[p.seat] : ''}`, 19, 'bold', w - 2 * pad - left - room), left, infoY + infoH / 2, 19, '#ffffff', 'left', 'bold');
      return;
    }
    let info = `${p.name}${this._players[p.seat] ? ' · ' + this._players[p.seat] : ''}   pool ${p.pool}   VP ${p.vp}`;
    if (p.ousted) info += '   OUSTED';
    text(g, info, pad, infoY + infoH / 2, 14, '#ffffff', 'left', 'bold');
    let x = pad + measure(g, info, 14, 'bold') + 14;
    if (s.edge === p.seat) {
      badge(g, 'EDGE', x, infoY + 2, '#c9302c');
      if (this._prompt && this.edgeChoices.length && p.seat === this._view) {
        this.edgeHit = { x, y: infoY + 2, w: 44, h: 18, inv: g.getTransform().inverse() };
        const pm = this._prompt.mode;
        g.save();
        g.strokeStyle = pm === 'window' ? '#8fd3ff' : '#ffd27a';
        g.globalAlpha = pm === 'window' ? 0.3 + 0.6 * (0.5 + 0.5 * Math.sin(performance.now() / 450)) : 1;
        g.lineWidth = 2.5;
        g.shadowColor = g.strokeStyle;
        g.shadowBlur = 8;
        roundRect(g, x, infoY + 2, 44, 18, 5);
        g.stroke();
        g.restore();
      }
      x += 52;
    }
    text(g, `library ${p.library} · crypt ${p.crypt} · ash heap ${p.ashHeap}`, x, infoY + infoH / 2, 12, '#cfd8cf', 'left');
  }

  // the middle of a box (a card, a name plate, a region) in the canvas's own pixels, from where it was drawn
  centre(rec) {
    if (!rec) return null;
    const m = rec.m || (rec.inv && rec.inv.inverse());
    if (!m) return null;
    const pt = m.transformPoint(new DOMPoint(rec.x + rec.w / 2, rec.y + rec.h / 2));
    const k = this.dpr || 1;
    return { x: pt.x / k, y: pt.y / k };
  }

  // the action running: the cards played in it beside the acting minion, in order (the action card first), and a curved
  // arrow from the action to each of its targets: a Methuselah's name line for a bleed, a minion or a card, or the
  // uncontrolled region or hand where the target is a card the viewer can't see. A "D" marks a directed action.
  // Nothing of it is above `top`.
  drawStack(g, s, st, w, h, top) {
    this.stackHits = [];
    const hitOf = iid => this.hits.slice().reverse().find(x => x.iid === iid);
    const actor = hitOf(st.actor);
    const ac = actor ? this.centre(actor) : null;
    if (!ac) return;
    const open = this._stackOpen !== false;
    const cw = 58, ch = 81, step = cw * 0.62;
    const n = st.entries.length;
    const boxW = n ? cw + (n - 1) * step + 16 : 0;
    // beside the acting minion: to its right, or its left when there is no room
    const am = actor.inv.inverse();
    const half = Math.hypot(am.a, am.b) * actor.w / (this.dpr || 1) / 2 || 30;
    const tabW = 74, tabH = 18;
    const wide = Math.max(boxW, tabW);
    let x0 = ac.x + half + 8;
    if (x0 + wide > w - 4) x0 = Math.max(4, Math.min(w - 4 - wide, ac.x - half - 8 - wide));
    if (x0 < 4) x0 = 4;
    const y0 = Math.min(Math.max(ac.y - ch / 2 - 8, top + tabH + 6), Math.max(top + tabH + 6, h - ch - 40));
    const colours = { action: '#ffd27a', ability: '#ffd27a', modifier: '#8fd3ff', reaction: '#7fe0b0', combat: '#ff8f7a', strike: '#ff8f7a', card: '#cfd8cf' };
    let origin = ac;
    // combat: the two minions, joined by arrows both ways, with the round and the range between them
    if (st.combat) {
      const ca = hitOf(st.combat.acting), cb = hitOf(st.combat.opposing);
      const pa = ca && this.centre(ca), pb = cb && this.centre(cb);
      if (pa && pb) {
        this.arrow(g, pa, pb, null, '#ff6a4d');
        this.arrow(g, pb, pa, null, '#ff6a4d');
        const mx = (pa.x + pb.x) / 2, my = (pa.y + pb.y) / 2;
        const label = `combat · round ${st.combat.round} · ${st.combat.range} range`;
        g.save();
        g.font = font(11, 'bold');
        const lw = g.measureText(label).width + 14;
        g.fillStyle = 'rgba(40,12,8,0.88)';
        roundRect(g, mx - lw / 2, my - 10, lw, 20, 10);
        g.fill();
        g.strokeStyle = '#ff6a4d';
        g.lineWidth = 1.5;
        g.stroke();
        g.restore();
        text(g, label, mx, my, 11, '#ffb4a3', 'center', 'bold');
      }
    }
    // the tab: collapses and opens the strip (its cards are hidden, the arrows stay)
    if (n) {
      this.stackHits.push({ x: x0, y: y0 - tabH - 4, w: tabW, h: tabH, kind: 'toggle' });
      g.save();
      g.fillStyle = 'rgba(8,24,14,0.9)';
      roundRect(g, x0, y0 - tabH - 4, tabW, tabH, 6);
      g.fill();
      g.strokeStyle = '#ffd27a';
      g.lineWidth = 1.2;
      g.stroke();
      g.restore();
      text(g, `${open ? '▾' : '▸'} ${st.combat ? 'COMBAT' : 'ACTION'} ${n}`, x0 + 7, y0 - tabH / 2 - 4, 10, '#ffd27a', 'left', 'bold');
      origin = { x: x0 + tabW / 2, y: y0 - tabH / 2 - 4 };
    }
    if (n && open) {
      g.save();
      g.fillStyle = 'rgba(8,24,14,0.82)';
      roundRect(g, x0 - 4, y0 - 4, boxW, ch + 28, 8);
      g.fill();
      g.strokeStyle = '#ffd27a';
      g.lineWidth = 1.5;
      g.stroke();
      st.entries.forEach((e, i) => {
        const x = x0 + i * step;
        const c = e.card;
        const img = this.image(c.id);
        g.save();
        roundRect(g, x, y0, cw, ch, 6);
        g.clip();
        if (img) g.drawImage(img, x, y0, cw, ch);
        else { g.fillStyle = KIND[c.kind] || KIND.card; g.fillRect(x, y0, cw, ch); wrap(g, c.name, x + 3, y0 + 3, cw - 6, ch - 6, 9); }
        g.restore();
        roundRect(g, x, y0, cw, ch, 6);
        g.strokeStyle = colours[e.role] || colours.card;
        g.lineWidth = 2;
        g.stroke();
        // a card is covered by the next one but its left strip stays on top of the one before: hover is by strip
        this.stackHits.push({ x, y: y0, w: i === n - 1 ? cw : step, h: ch, kind: 'card', id: c.id, iid: c.iid, name: c.name });
        const who = s.seats[e.seat] ? s.seats[e.seat].name : '';
        g.save();
        g.beginPath();
        g.rect(x, y0 + ch + 1, step, 20);
        g.clip();
        text(g, e.role, x + 2, y0 + ch + 9, 9, colours[e.role] || colours.card, 'left', 'bold');
        text(g, who.slice(0, 9), x + 2, y0 + ch + 19, 8, 'rgba(230,240,230,0.7)', 'left');
        g.restore();
      });
      g.restore();
      origin = { x: x0 + cw / 2, y: y0 + ch / 2 };
    }
    for (const a of st.aims) {
      let to = null;
      if (a.kind === 'seat') to = this.centre(this.plates[a.seat]);
      else if (a.kind === 'card') to = this.centre(hitOf(a.iid));
      // a hidden card: its region (hand, uncontrolled), else the Methuselah's name line (library, crypt, stored)
      else to = this.centre(this.regions[a.seat + ':' + a.region] || this.plates[a.seat]);
      if (to) this.arrow(g, origin, to, st.directed && a.kind !== 'region' ? 'D' : null);
    }
  }

  // a curved arrow from one point to another, with an arrow head; `tag` is a small letter in a circle at its tip
  arrow(g, from, to, tag, colour) {
    const dx = to.x - from.x, dy = to.y - from.y, d = Math.hypot(dx, dy);
    if (d < 6) return;
    const cx = (from.x + to.x) / 2 - dy * 0.22, cy = (from.y + to.y) / 2 + dx * 0.22;
    // stop a little short of the target, along the curve's end tangent
    const tx = to.x - cx, ty = to.y - cy, tl = Math.hypot(tx, ty) || 1;
    const stop = Math.min(26, d / 3);
    const ex = to.x - tx / tl * stop, ey = to.y - ty / tl * stop;
    g.save();
    g.strokeStyle = colour || '#ffd27a';
    g.fillStyle = colour || '#ffd27a';
    g.lineWidth = 3;
    g.lineCap = 'round';
    g.shadowColor = 'rgba(0,0,0,0.8)';
    g.shadowBlur = 5;
    g.beginPath();
    g.moveTo(from.x, from.y);
    g.quadraticCurveTo(cx, cy, ex, ey);
    g.stroke();
    const ux = tx / tl, uy = ty / tl;
    g.beginPath();
    g.moveTo(ex + ux * 10, ey + uy * 10);
    g.lineTo(ex - uy * 7, ey + ux * 7);
    g.lineTo(ex + uy * 7, ey - ux * 7);
    g.closePath();
    g.fill();
    if (tag) {
      g.shadowBlur = 0;
      g.beginPath();
      g.arc(ex + ux * 22, ey + uy * 22, 9, 0, 2 * Math.PI);
      g.fillStyle = '#1b2d20';
      g.fill();
      g.lineWidth = 1.5;
      g.stroke();
      text(g, tag, ex + ux * 22, ey + uy * 22, 11, '#ffd27a', 'center', 'bold');
    }
    g.restore();
  }

  // a row of cards in a box, shrunk (then overlapped) to fit. A card with cards on it is a stack, as on a table: the
  // cards on it tucked under it, each sticking out by its title band (a card on one of those further out), above the
  // card, or to its right when it is locked and the whole stack is turned sideways.
  cards(g, list, x, y, bw, bh) {
    if (!list || !list.length || bh < 10) return;
    const under = list.map(c => stacked(c));
    // the box's height holds the tallest upright stack: the card plus a title band for each card under it
    const rise = Math.max(0, ...list.map((c, i) => c.locked ? 0 : under[i].length));
    let ch = Math.max(10, bh / (1 + PEEK * rise));
    let cw = ch * 0.72;
    const slot = i => (list[i].locked ? ch + under[i].length * PEEK * ch : cw) + 6;
    let total = list.reduce((a, c, i) => a + slot(i), 0);
    if (total > bw) {
      const f = Math.max(0.45, bw / total);
      ch *= f; cw *= f;
      total = list.reduce((a, c, i) => a + slot(i), 0);
    }
    const step = total > bw ? (bw - slot(list.length - 1)) / Math.max(1, list.length - 1) : null;
    const peek = PEEK * ch;
    const base = y + rise * peek; // the top of an upright card; the bands of the cards under it are above
    let cx = x;
    list.forEach((c, i) => {
      const n = under[i].length;
      if (c.locked) {
        const yy = base + ch - cw; // a sideways card sits on the same bottom line
        for (let k = n; k >= 1; k--) this.face(g, under[i][k - 1], cx + k * peek, yy, ch, cw, true, peek);
        this.face(g, c, cx, yy, ch, cw, true, 0);
      } else {
        for (let k = n; k >= 1; k--) this.face(g, under[i][k - 1], cx, base - k * peek, cw, ch, false, peek);
        this.face(g, c, cx, base, cw, ch, false, 0);
      }
      cx += step === null ? slot(i) : step;
    });
  }

  // one card in a box of w x h: its image (turned a quarter clockwise into a landscape box when `sideways`), or a
  // coloured card with its name when there is none. A locked card is dimmed. Its counters go on its top corner: blood,
  // or life (green) on an ally, retainer or imbued; a card tucked under another (`band`: the strip of it that shows)
  // gets a counter small enough to stay in that strip.
  face(g, c, x, y, w, h, sideways, band) {
    if (this.cardTurn) {
      // the card alone is turned 180 degrees about its own middle
      g.save();
      g.translate(x + w / 2, y + h / 2);
      g.rotate(Math.PI);
      g.translate(-x - w / 2, -y - h / 2);
      this.face1(g, c, x, y, w, h, sideways, band);
      g.restore();
    } else this.face1(g, c, x, y, w, h, sideways, band);
  }

  face1(g, c, x, y, w, h, sideways, band) {
    this.hits.push({ x, y, w, h, id: c.id, iid: c.iid, name: c.name, back: !!c.back, zone: this.ctx.zone, seat: this.ctx.seat, inv: g.getTransform().inverse() });
    const img = c.back ? false : this.image(c.id);
    const r = Math.min(8, Math.min(w, h) / 8);
    g.save();
    roundRect(g, x, y, w, h, r);
    g.clip();
    g.translate(x, y);
    let pw = w, ph = h;
    if (sideways) {
      g.translate(w, 0);
      g.rotate(Math.PI / 2);
      pw = h; ph = w;
    }
    if (img) {
      g.drawImage(img, 0, 0, pw, ph);
    } else if (c.back) {
      g.fillStyle = '#4a1219';
      g.fillRect(0, 0, pw, ph);
      g.strokeStyle = '#a8575f';
      g.lineWidth = 1.5;
      g.strokeRect(pw * 0.12, ph * 0.1, pw * 0.76, ph * 0.8);
      text(g, 'VTES', pw / 2, ph / 2, Math.max(7, pw / 5), '#a8575f', 'center', 'bold');
    } else {
      g.fillStyle = KIND[c.kind] || KIND.card;
      g.fillRect(0, 0, pw, ph);
      const fs = Math.max(8, Math.min(13, pw / 7));
      wrap(g, c.name, 4, 3, pw - 8, ph - 6, fs);
      if (c.capacity) text(g, String(c.capacity), 4, ph - fs * 0.7, fs, '#d9c9a0', 'left');
    }
    g.restore();
    if (c.locked) {
      g.fillStyle = 'rgba(0,0,0,0.3)';
      roundRect(g, x, y, w, h, r);
      g.fill();
    }
    roundRect(g, x, y, w, h, r);
    g.strokeStyle = img ? 'rgba(0,0,0,0.7)' : (c.locked ? '#8a8a8a' : '#e8dcc0');
    g.lineWidth = 1.2;
    g.stroke();
    const mine = this._prompt && !this.busy && c.iid >= 0 ? this.byCard.get(c.iid) : null;
    if (mine) this.glow(g, x, y, w, h, r, mine, band);
    if (c.counters) {
      let cr = Math.max(7, Math.min(14, Math.min(w, h) / 5));
      if (band) cr = Math.max(5, Math.min(cr, band * 0.45));
      counter(g, c.counters, x + w - 2, y + (band ? Math.max(1, band / 2 - cr) : 2), cr, LIFE.has(c.kind));
    }
  }
}

// a seat's minimum width in seat units, and how the uncontrolled / torpor / graveyard row and the hand share its width
const BASE = 760;
// a seat's height, and its minimum width where the seats lie one by one
const SEAT = 520;
const LISTED = 640;
const SPLIT = [0.5, 0.3, 0.2, 0.6];

// the width a row of cards takes at the size a box of height bh gives them
function cardsWidth(list, bh) {
  const rise = Math.max(0, ...list.map(c => c.locked ? 0 : stacked(c).length));
  const ch = Math.max(10, bh / (1 + PEEK * rise));
  return list.reduce((a, c) => a + (c.locked ? ch + stacked(c).length * PEEK * ch : ch * 0.72) + 6, 0);
}

// how far a card under another sticks out: about the title band of a card's image
const PEEK = 0.13;

// minions and retainers whose counters are life, not blood
const LIFE = new Set(['ally', 'retainer', 'imbued']);

// the cards under a card, nearest first: its own cards, each followed by the cards on it (a tree, flattened)
function stacked(c) {
  const out = [];
  const walk = card => {
    for (const a of card.attached || []) {
      out.push(a);
      walk(a);
    }
  };
  walk(c);
  return out;
}

function roundRect(g, x, y, w, h, r) {
  g.beginPath();
  g.moveTo(x + r, y);
  g.arcTo(x + w, y, x + w, y + h, r);
  g.arcTo(x + w, y + h, x, y + h, r);
  g.arcTo(x, y + h, x, y, r);
  g.arcTo(x, y, x + w, y, r);
  g.closePath();
}

function font(size, weight) { return `${weight || 'normal'} ${size}px system-ui, sans-serif`; }

function text(g, s, x, y, size, color, align, weight, maxWidth) {
  g.font = font(size, weight);
  g.fillStyle = color;
  g.textAlign = align || 'left';
  g.textBaseline = 'middle';
  if (maxWidth) g.fillText(s, x, y, maxWidth); else g.fillText(s, x, y);
}

function measure(g, s, size, weight) {
  g.font = font(size, weight);
  return g.measureText(s).width;
}

// as much of a text as fits
function cut(g, s, size, weight, room) {
  if (measure(g, s, size, weight) <= room) return s;
  let n = s.length;
  while (n > 0 && measure(g, s.slice(0, n) + '\u2026', size, weight) > room) n--;
  return s.slice(0, n).trimEnd() + '\u2026';
}

function label(g, s, x, y, large) { text(g, s.toUpperCase(), x, y + 6, large ? 14 : 10, 'rgba(230,240,230,0.55)', 'left', 'bold'); }

function badge(g, s, x, y, color) {
  g.fillStyle = color;
  roundRect(g, x, y, 44, 18, 5);
  g.fill();
  text(g, s, x + 22, y + 9, 11, '#fff', 'center', 'bold');
}

function counter(g, n, right, top, r, life) {
  g.beginPath();
  g.arc(right - r, top + r, r, 0, Math.PI * 2);
  g.fillStyle = life ? '#1f7a3a' : '#b3121b';
  g.fill();
  g.strokeStyle = life ? '#a8f0bc' : '#ffb3b3';
  g.lineWidth = 1;
  g.stroke();
  text(g, String(n), right - r, top + r + 0.5, r * 1.1, '#fff', 'center', 'bold');
}

function wrap(g, s, x, y, w, h, size) {
  g.font = font(size, 'bold');
  g.fillStyle = '#f7efdc';
  g.textAlign = 'left';
  g.textBaseline = 'top';
  const words = s.split(' ');
  const lh = size * 1.15;
  const maxLines = Math.max(1, Math.floor((h - size) / lh));
  let line = '', lines = [];
  for (const word of words) {
    const t = line ? line + ' ' + word : word;
    if (g.measureText(t).width > w && line) { lines.push(line); line = word; } else line = t;
  }
  if (line) lines.push(line);
  if (lines.length > maxLines) {
    lines = lines.slice(0, maxLines);
    lines[maxLines - 1] += '…';
  }
  lines.forEach((l, i) => g.fillText(l, x, y + i * lh, w));
}

customElements.define('vtes-table', VtesTable);
