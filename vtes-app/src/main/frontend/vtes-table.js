// <vtes-table>: the table of a VTES game drawn on a canvas. Each card is drawn with its image (card-image/<id>.jpg,
// served to logged-in users only) once it has loaded, or as a coloured card with its name when there is none; hovering a
// card shows its image large. The server sets `state` to a JSON snapshot
// (vtes-app TableSnapshot.toJson); the element redraws on every change and on resize. The seats sit around the table as
// at a real one: a regular polygon (two face each other, three a triangle, four a square...), each seat turned to face its
// Methuselah, and `viewSeat` is the one at the bottom, read straight. Each seat has its ready region nearest the middle,
// then torpor, cards in play, the uncontrolled region and the hand in one row, then a line with the Methuselah. Locked
// cards are turned sideways, and cards on a minion are tucked under it with their titles showing, as at a table; life
// counters (allies, retainers) are green.

const KIND = {
  vampire: '#6b1d24', imbued: '#6b4a1d', ally: '#25502f', retainer: '#2f4f4f', equipment: '#34455e',
  master: '#4a2f63', event: '#5e3a2a', political_action: '#6a5a1c', action: '#4f3a28',
  action_modifier: '#3d3d55', reaction: '#28485a', combat: '#5a2a2a', card: '#3a3a3a',
};

class VtesTable extends HTMLElement {
  constructor() {
    super();
    const root = this.attachShadow({ mode: 'open' });
    root.innerHTML = '<style>:host{display:block;position:relative;min-height:300px;overflow:hidden}'
      + 'canvas{position:absolute;inset:0;width:100%;height:100%}'
      + 'img{position:absolute;display:none;width:240px;border-radius:12px;box-shadow:0 6px 24px rgba(0,0,0,.7);pointer-events:none;z-index:2}'
      + '.modal{position:absolute;inset:0;display:none;background:rgba(0,0,0,.6);z-index:3;align-items:center;justify-content:center}'
      + '.panel{background:#102a18;border:1px solid #8a8a5a;border-radius:10px;max-width:90%;max-height:85%;display:flex;flex-direction:column;color:#e6f0e6;font:14px system-ui,sans-serif}'
      + '.panel h3{margin:0;padding:10px 14px;display:flex;justify-content:space-between;font-size:15px}'
      + '.panel button{background:none;border:0;color:inherit;font-size:18px;cursor:pointer}'
      + '.grid{overflow:auto;padding:0 14px 14px;display:flex;flex-wrap:wrap;gap:8px}'
      + '.grid img{position:static;display:block;width:130px;pointer-events:auto;box-shadow:none;border-radius:8px}'
      + '</style><canvas></canvas><img alt=""><div class="modal"><div class="panel"><h3><span></span><button>\u2715</button></h3><div class="grid"></div></div></div>';
    this.modal = root.querySelector('.modal');
    this.modal.addEventListener('click', e => { if (e.target === this.modal || e.target.tagName === 'BUTTON') this.modal.style.display = 'none'; });
    this.canvas = root.querySelector('canvas');
    this.preview = root.querySelector('img');
    this._state = null;
    this._view = 0;
    this._flip = false;
    this._upright = false;
    this.cardTurn = false;
    this.dpr = 1;
    this.hits = [];
    this.zones = [];
    this.images = new Map();
    this.pending = false;
    this.resizer = new ResizeObserver(() => this.draw());
    this.cam = { x: 0, y: 0, k: 1 }; // the viewport: the table is drawn scaled by k and moved by (x, y)
    this.drag = null;
    this.canvas.style.cursor = 'grab';
    this.canvas.addEventListener('mousemove', e => this.move(e));
    this.canvas.addEventListener('mousedown', e => this.press(e));
    this.onUp = () => this.release();
    this.canvas.addEventListener('wheel', e => this.wheel(e), { passive: false });
    this.canvas.addEventListener('dblclick', e => this.dbl(e));
    this.canvas.addEventListener('mouseleave', () => { this.preview.style.display = 'none'; });
  }

  connectedCallback() { this.resizer.observe(this); window.addEventListener('mouseup', this.onUp); this.draw(); }
  disconnectedCallback() { this.resizer.disconnect(); window.removeEventListener('mouseup', this.onUp); }

  set state(json) {
    this._state = json ? JSON.parse(json) : null;
    this.draw();
  }
  set viewSeat(v) {
    this._view = Number.isInteger(v) ? v : 0;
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
  get upright() { return this._upright; }
  get flip() { return this._flip; }
  get viewSeat() { return this._view; }
  get state() { return this._state ? JSON.stringify(this._state) : null; }

  // the card's image: null until it has loaded (then the table is drawn again), false when there is none
  image(id) {
    let e = this.images.get(id);
    if (!e) {
      e = { img: new Image(), ok: null };
      e.img.onload = () => { e.ok = true; this.redraw(); };
      e.img.onerror = () => { e.ok = false; };
      e.img.src = new URL(`card-image/${id}.jpg`, document.baseURI).href;
      this.images.set(id, e);
    }
    return e.ok ? e.img : e.ok;
  }

  redraw() {
    if (this.pending) return;
    this.pending = true;
    requestAnimationFrame(() => { this.pending = false; this.draw(); });
  }

  press(ev) {
    if (ev.button !== 0) return;
    this.drag = { x: ev.clientX, y: ev.clientY, moved: false };
    this.canvas.style.cursor = 'grabbing';
    this.preview.style.display = 'none';
  }

  release() {
    this.drag = null;
    this.canvas.style.cursor = 'grab';
  }

  move(ev) {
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
    this.preview.style.display = 'none';
    this.redraw();
  }

  // double click: a graveyard opens its cards in a panel, anywhere else the view is reset
  dbl(ev) {
    const r = this.canvas.getBoundingClientRect();
    const x = ev.clientX - r.left, y = ev.clientY - r.top;
    for (const z of this.zones) {
      const p = z.inv.transformPoint(new DOMPoint(x * this.dpr, y * this.dpr));
      if (p.x >= z.x && p.x <= z.x + z.w && p.y >= z.y && p.y <= z.y + z.h) {
        this.modal.querySelector('h3 span').textContent = `${z.title} (${z.list.length})`;
        const grid = this.modal.querySelector('.grid');
        grid.textContent = '';
        for (const c of z.list) {
          const im = document.createElement('img');
          im.alt = c.name; im.title = c.name;
          im.src = new URL(`card-image/${c.id}.jpg`, document.baseURI).href;
          grid.appendChild(im);
        }
        this.modal.style.display = 'flex';
        return;
      }
    }
    this.cam = { x: 0, y: 0, k: 1 };
    this.draw();
  }

  hover(ev) {
    const r = this.canvas.getBoundingClientRect();
    const x = ev.clientX - r.left, y = ev.clientY - r.top;
    let hit = null;
    for (const c of this.hits) {
      const p = c.inv.transformPoint(new DOMPoint(x * this.dpr, y * this.dpr)); // into the card's own frame
      if (p.x >= c.x && p.x <= c.x + c.w && p.y >= c.y && p.y <= c.y + c.h) hit = c; // the last drawn is on top
    }
    const img = hit ? this.image(hit.id) : null;
    if (!img) { this.preview.style.display = 'none'; return; }
    if (this.preview.dataset.id !== String(hit.id)) {
      this.preview.src = img.src;
      this.preview.dataset.id = String(hit.id);
    }
    const pw = 240, ph = 240 * 1.4;
    let px = x + 18, py = y - ph / 2;
    if (px + pw > r.width) px = x - pw - 18;
    py = Math.max(4, Math.min(r.height - ph - 4, py));
    this.preview.style.left = `${Math.max(4, px)}px`;
    this.preview.style.top = `${py}px`;
    this.preview.style.display = 'block';
  }

  draw() {
    this.hits = [];
    this.zones = [];
    const w = this.clientWidth, h = this.clientHeight;
    if (!w || !h) return;
    const dpr = window.devicePixelRatio || 1;
    this.dpr = dpr;
    this.canvas.width = Math.round(w * dpr);
    this.canvas.height = Math.round(h * dpr);
    const g = this.canvas.getContext('2d');
    g.setTransform(dpr, 0, 0, dpr, 0, 0);
    g.fillStyle = '#16351f';
    g.fillRect(0, 0, w, h);
    const s = this._state;
    if (!s) {
      text(g, 'Choose the decks and a seed, then press Play.', w / 2, h / 2, 16, '#cfd8cf', 'center');
      return;
    }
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
      const rows = [[line, 13, '#f2e6c9', 'bold']];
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
        text(g, t, cx, cy - bh / 2 + 5 + lh * (i + 0.5), size, color, 'center', weight);
        g.restore();
      });
    }
    g.restore();
  }

  // one Methuselah's half, top to bottom: the cards in play (masters, locations...); the minions (ready region); the
  // uncontrolled region and torpor; the hand, narrow and overlapped; a line with the Methuselah.
  // The seat is laid out at a fixed height (VH) and scaled to the space it has, so the rows keep their proportions
  // however short or wide the space is, and the cards get the room a row of that height gives them.
  drawSeat(g, s, p, hh, w) {
    const VH = 520;
    const f = hh / VH;
    // the seat is only as wide as its cards need (at least BASE units), up to the space there is
    const wl = Math.min(w / f, Math.max(BASE, this.seatNeed(p, VH)));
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
    const infoH = 22;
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
      label(g, name + (list.length ? ` (${list.length})` : ''), x, ys[i] + 2);
      this.cards(g, list, x, ys[i] + 16, width - 8, hs[i] - 20);
    };
    row(0, 'In play', p.inPlay, pad, bw);
    row(1, 'Ready', p.ready, pad, bw);
    const ux = pad, tx = pad + bw * SPLIT[0], gx = tx + bw * SPLIT[1];
    row(2, 'Uncontrolled', p.uncontrolled, ux, bw * SPLIT[0]);
    row(2, 'Torpor', p.torpor, tx, bw * SPLIT[1]);
    // the graveyard: the ash heap, only its top card shown; a double click opens all of it
    const ash = p.ash || [];
    label(g, 'Graveyard' + (ash.length ? ` (${ash.length})` : ''), gx, ys[2] + 2);
    const gh = hs[2] - 20;
    if (ash.length) this.cards(g, [ash[ash.length - 1]], gx, ys[2] + 16, bw * SPLIT[2] - 8, gh);
    else { g.strokeStyle = 'rgba(255,255,255,0.15)'; g.strokeRect(gx, ys[2] + 16, gh * 0.72, gh); }
    this.zones.push({ x: gx, y: ys[2] + 16, w: Math.max(gh * 0.72, 20), h: gh, list: ash, title: p.name + ': graveyard', inv: g.getTransform().inverse() });
    g.fillStyle = 'rgba(255,255,255,0.08)';
    g.fillRect(tx - 4, ys[2] + 4, 1, hs[2] - 8);
    g.fillRect(gx - 4, ys[2] + 4, 1, hs[2] - 8);
    row(3, 'Hand', p.hand, pad, bw * SPLIT[3]);

    // the Methuselah
    g.fillStyle = 'rgba(0,0,0,0.3)';
    g.fillRect(0, infoY, w, infoH);
    let info = `${p.name}   pool ${p.pool}   VP ${p.vp}`;
    if (p.ousted) info += '   OUSTED';
    text(g, info, pad, infoY + infoH / 2, 14, '#ffffff', 'left', 'bold');
    let x = pad + measure(g, info, 14, 'bold') + 14;
    if (s.edge === p.seat) { badge(g, 'EDGE', x, infoY + 2, '#c9302c'); x += 52; }
    text(g, `library ${p.library} · crypt ${p.crypt} · ash heap ${p.ashHeap}`, x, infoY + infoH / 2, 12, '#cfd8cf', 'left');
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
    this.hits.push({ x, y, w, h, id: c.id, inv: g.getTransform().inverse() });
    const img = this.image(c.id);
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
    if (c.counters) {
      let cr = Math.max(7, Math.min(14, Math.min(w, h) / 5));
      if (band) cr = Math.max(5, Math.min(cr, band * 0.45));
      counter(g, c.counters, x + w - 2, y + (band ? Math.max(1, band / 2 - cr) : 2), cr, LIFE.has(c.kind));
    }
  }
}

// a seat's minimum width in seat units, and how the uncontrolled / torpor / graveyard row and the hand share its width
const BASE = 760;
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

function text(g, s, x, y, size, color, align, weight) {
  g.font = font(size, weight);
  g.fillStyle = color;
  g.textAlign = align || 'left';
  g.textBaseline = 'middle';
  g.fillText(s, x, y);
}

function measure(g, s, size, weight) {
  g.font = font(size, weight);
  return g.measureText(s).width;
}

function label(g, s, x, y) { text(g, s.toUpperCase(), x, y + 6, 10, 'rgba(230,240,230,0.55)', 'left', 'bold'); }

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
