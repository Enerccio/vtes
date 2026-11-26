// <vtes-table>: the table of a VTES game drawn on a canvas. The server sets `state` to a JSON snapshot
// (vtes-app TableSnapshot.toJson); the element redraws on every change and on resize. Two seats: seat 1 at the top,
// seat 0 at the bottom, each with its ready region nearest the middle, then torpor and cards in play, then the
// uncontrolled region and the hand. Locked cards are turned sideways, as at a table.

const KIND = {
  vampire: '#6b1d24', imbued: '#6b4a1d', ally: '#25502f', retainer: '#2f4f4f', equipment: '#34455e',
  master: '#4a2f63', event: '#5e3a2a', political_action: '#6a5a1c', action: '#4f3a28',
  action_modifier: '#3d3d55', reaction: '#28485a', combat: '#5a2a2a', card: '#3a3a3a',
};

class VtesTable extends HTMLElement {
  constructor() {
    super();
    const root = this.attachShadow({ mode: 'open' });
    root.innerHTML = '<style>:host{display:block;position:relative;min-height:300px}canvas{position:absolute;inset:0;width:100%;height:100%}</style><canvas></canvas>';
    this.canvas = root.querySelector('canvas');
    this._state = null;
    this.resizer = new ResizeObserver(() => this.draw());
  }

  connectedCallback() { this.resizer.observe(this); this.draw(); }
  disconnectedCallback() { this.resizer.disconnect(); }

  set state(json) {
    this._state = json ? JSON.parse(json) : null;
    this.draw();
  }
  get state() { return this._state ? JSON.stringify(this._state) : null; }

  draw() {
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

  // one Methuselah's half; `top` mirrors the order of the rows so the ready regions face each other
  drawSeat(g, s, p, y0, hh, w, top) {
    const pad = 8;
    const rows = top ? [0.28, 0.24, 0.48] : [0.48, 0.24, 0.28];
    const ys = [];
    let y = y0;
    for (const r of rows) { ys.push([y, hh * r]); y += hh * r; }
    const [readyRow, midRow, infoRow] = top ? [ys[2], ys[1], ys[0]] : [ys[0], ys[1], ys[2]];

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
    label(g, 'Ready', pad, readyRow[0] + 4);
    this.cards(g, p.ready, pad, readyRow[0] + 18, w - 2 * pad, readyRow[1] - 22, true);

    // torpor (left third) and cards in play (the rest)
    const tw = Math.max(160, (w - 3 * pad) / 3);
    label(g, 'Torpor', pad, midRow[0] + 4);
    this.cards(g, p.torpor, pad, midRow[0] + 18, tw, midRow[1] - 22, true);
    label(g, 'In play', 2 * pad + tw, midRow[0] + 4);
    this.cards(g, p.inPlay, 2 * pad + tw, midRow[0] + 18, w - 3 * pad - tw, midRow[1] - 22, false);

    // the Methuselah, then the uncontrolled region and the hand
    const iy = infoRow[0];
    const ih = infoRow[1];
    g.fillStyle = 'rgba(0,0,0,0.25)';
    g.fillRect(0, iy, w, ih);
    let info = `${p.name}   pool ${p.pool}   VP ${p.vp}`;
    if (p.ousted) info += '   OUSTED';
    text(g, info, pad, iy + 13, 15, '#ffffff', 'left', 'bold');
    let x = pad + measure(g, info, 15, 'bold') + 14;
    if (s.edge === p.seat) { badge(g, 'EDGE', x, iy + 4, '#c9302c'); x += 52; }
    text(g, `library ${p.library} · crypt ${p.crypt} · ash heap ${p.ashHeap} · hand ${p.hand.length}`,
      x, iy + 13, 12, '#cfd8cf', 'left');
    const uw = (w - 3 * pad) * 0.45;
    label(g, 'Uncontrolled', pad, iy + 26);
    this.cards(g, p.uncontrolled, pad, iy + 40, uw, ih - 44, false);
    label(g, 'Hand', 2 * pad + uw, iy + 26);
    this.cards(g, p.hand, 2 * pad + uw, iy + 40, w - 3 * pad - uw, ih - 44, false);
  }

  // a row of cards in a box, shrunk (then overlapped) to fit; attached cards as chips under their host
  cards(g, list, x, y, bw, bh, withAttached) {
    if (!list || !list.length || bh < 16) return;
    const chipH = withAttached && list.some(c => c.attached.length) ? 14 : 0;
    const maxChips = chipH ? Math.min(3, Math.max(...list.map(c => c.attached.length))) : 0;
    let ch = Math.max(14, bh - chipH * maxChips);
    let cw = ch * 0.72;
    const slot = c => (c.locked ? ch : cw) + 6;
    let total = list.reduce((a, c) => a + slot(c), 0);
    if (total > bw) {
      const f = Math.max(0.45, bw / total);
      ch *= f; cw *= f;
      total = list.reduce((a, c) => a + slot(c), 0);
    }
    const step = total > bw ? (bw - slot(list[list.length - 1])) / Math.max(1, list.length - 1) : null;
    let cx = x;
    for (const c of list) {
      const sw = slot(c);
      this.card(g, c, cx, y, cw, ch);
      if (maxChips) {
        let yy = y + ch + 2;
        const shown = c.attached.slice(0, 3);
        for (const a of shown) {
          chip(g, a, cx, yy, sw - 6, chipH - 2);
          yy += chipH;
        }
        if (c.attached.length > 3) text(g, `+${c.attached.length - 3}`, cx + sw - 8, yy - 6, 10, '#fff', 'right');
      }
      cx += step === null ? sw : step;
    }
  }

  card(g, c, x, y, cw, ch) {
    const locked = c.locked;
    const w = locked ? ch : cw, h = locked ? cw : ch;
    const yy = locked ? y + (ch - cw) : y;
    g.save();
    g.fillStyle = KIND[c.kind] || KIND.card;
    roundRect(g, x, yy, w, h, Math.min(8, w / 8));
    g.fill();
    g.strokeStyle = locked ? '#8a8a8a' : '#e8dcc0';
    g.lineWidth = 1.2;
    g.stroke();
    const fs = Math.max(8, Math.min(13, w / 7));
    wrap(g, c.name, x + 5, yy + 5, w - 10, h - 10, fs);
    if (c.capacity) text(g, String(c.capacity), x + 5, yy + h - fs * 0.7, fs, '#d9c9a0', 'left');
    if (c.counters) counter(g, c.counters, x + w - 2, yy + 2, Math.max(9, Math.min(14, w / 6)));
    if (locked) text(g, 'locked', x + w - 5, yy + h - fs * 0.7, Math.max(8, fs - 2), '#bbbbbb', 'right');
    g.restore();
  }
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

function counter(g, n, right, top, r) {
  g.beginPath();
  g.arc(right - r, top + r, r, 0, Math.PI * 2);
  g.fillStyle = '#b3121b';
  g.fill();
  g.strokeStyle = '#ffb3b3';
  g.lineWidth = 1;
  g.stroke();
  text(g, String(n), right - r, top + r + 0.5, r * 1.1, '#fff', 'center', 'bold');
}

function chip(g, c, x, y, w, h) {
  g.fillStyle = KIND[c.kind] || KIND.card;
  roundRect(g, x, y, w, h, 3);
  g.fill();
  g.save();
  g.beginPath();
  g.rect(x, y, w - (c.counters ? 16 : 2), h);
  g.clip();
  text(g, c.name, x + 4, y + h / 2, Math.max(8, h - 4), '#f0f0f0', 'left');
  g.restore();
  if (c.counters) text(g, String(c.counters), x + w - 4, y + h / 2, Math.max(8, h - 4), '#ff8a8a', 'right', 'bold');
}

// the card's name in lines that fit, cut with an ellipsis when it runs out of room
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
