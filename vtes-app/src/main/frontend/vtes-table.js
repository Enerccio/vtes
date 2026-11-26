// <vtes-table>: the table of a VTES game drawn on a canvas. Each card is drawn with its image (card-image/<id>.jpg,
// served to logged-in users only) once it has loaded, or as a coloured card with its name when there is none; hovering a
// card shows its image large. The server sets `state` to a JSON snapshot
// (vtes-app TableSnapshot.toJson); the element redraws on every change and on resize. Two seats: seat 1 at the top,
// seat 0 at the bottom, each with its ready region nearest the middle, then torpor, cards in play, the uncontrolled
// region and the hand in one row, then a line with the Methuselah. Locked cards are turned sideways, and cards on a minion are
// tucked under it with their titles showing, as at a table; life counters (allies, retainers) are green.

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
      + '</style><canvas></canvas><img alt="">';
    this.canvas = root.querySelector('canvas');
    this.preview = root.querySelector('img');
    this._state = null;
    this.hits = [];
    this.images = new Map();
    this.pending = false;
    this.resizer = new ResizeObserver(() => this.draw());
    this.canvas.addEventListener('mousemove', e => this.hover(e));
    this.canvas.addEventListener('mouseleave', () => { this.preview.style.display = 'none'; });
  }

  connectedCallback() { this.resizer.observe(this); this.draw(); }
  disconnectedCallback() { this.resizer.disconnect(); }

  set state(json) {
    this._state = json ? JSON.parse(json) : null;
    this.draw();
  }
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

  hover(ev) {
    const r = this.canvas.getBoundingClientRect();
    const x = ev.clientX - r.left, y = ev.clientY - r.top;
    let hit = null;
    for (const c of this.hits) {
      if (x >= c.x && x <= c.x + c.w && y >= c.y && y <= c.y + c.h) hit = c; // the last drawn is on top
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
    const w = this.clientWidth, h = this.clientHeight;
    if (!w || !h) return;
    const dpr = window.devicePixelRatio || 1;
    this.canvas.width = Math.round(w * dpr);
    this.canvas.height = Math.round(h * dpr);
    const g = this.canvas.getContext('2d');
    g.setTransform(dpr, 0, 0, dpr, 0, 0);
    g.fillStyle = '#16351f';
    g.fillRect(0, 0, w, h);
    const s = this._state;
    if (!s) {
      text(g, 'Choose two decks and a seed, then press Play.', w / 2, h / 2, 16, '#cfd8cf', 'center');
      return;
    }
    const band = 44;
    const half = (h - band) / 2;
    const seats = s.seats;
    if (seats[1]) this.drawSeat(g, s, seats[1], 0, half, w, true);
    if (seats[0]) this.drawSeat(g, s, seats[0], half + band, half, w, false);
    // the middle band: turn, phase, the action running
    g.fillStyle = 'rgba(0,0,0,0.35)';
    g.fillRect(0, half, w, band);
    const turnName = seats[s.turnPlayer] ? seats[s.turnPlayer].name : '?';
    let line = `Turn ${s.turn} · ${turnName} · ${s.phase} phase`;
    if (s.over) line += ' · game over';
    text(g, line, 12, half + band / 2, 15, '#f2e6c9', 'left', 'bold');
    if (s.action) text(g, s.action, w - 12, half + band / 2, 14, '#ffd27a', 'right');
  }

  // one Methuselah's half, in three rows: the ready region; torpor, cards in play, the uncontrolled region and the hand
  // side by side; a line with the Methuselah. `top` mirrors the order, so the ready regions face each other.
  drawSeat(g, s, p, y0, hh, w, top) {
    const pad = 8;
    const infoH = 22;
    const readyH = (hh - infoH) * 0.55;
    const restH = hh - infoH - readyH;
    const readyY = top ? y0 + infoH + restH : y0;
    const restY = top ? y0 + infoH : y0 + readyH;
    const infoY = top ? y0 : y0 + hh - infoH;

    if (s.turnPlayer === p.seat && !s.over) {
      g.strokeStyle = 'rgba(255,210,122,0.55)';
      g.lineWidth = 3;
      g.strokeRect(2, y0 + 2, w - 4, hh - 4);
    }
    if (p.ousted) {
      g.fillStyle = 'rgba(0,0,0,0.45)';
      g.fillRect(0, y0, w, hh);
    }

    // ready region
    label(g, 'Ready', pad, readyY + 2);
    this.cards(g, p.ready, pad, readyY + 16, w - 2 * pad, readyH - 20);

    // torpor, in play, uncontrolled, hand: boxes in one row, separated by a faint line
    const boxes = [['Torpor', p.torpor, 0.18], ['In play', p.inPlay, 0.24],
      ['Uncontrolled', p.uncontrolled, 0.24], ['Hand', p.hand, 0.34]];
    let bx = pad;
    const bw = w - 2 * pad;
    for (const [name, list, share] of boxes) {
      const width = bw * share;
      if (bx > pad) {
        g.fillStyle = 'rgba(255,255,255,0.08)';
        g.fillRect(bx - 4, restY + 4, 1, restH - 8);
      }
      label(g, name + (list.length ? ` (${list.length})` : ''), bx, restY + 2);
      this.cards(g, list, bx, restY + 16, width - 8, restH - 20);
      bx += width;
    }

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
    this.hits.push({ x, y, w, h, id: c.id });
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
