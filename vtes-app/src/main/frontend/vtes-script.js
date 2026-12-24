// <vtes-script>: the text of a card script, in CodeMirror. The server calls restore(key, text, sent) when the element is shown, where `key` names the text:
// an element that takes the place of an earlier one goes on with its undo history, caret and place. It sets `value` (without taking the caret away), `marks`
// ([{line, column, error, text}]), `words` ({keywords: [name], words: [{name, kind, sign, doc}], icons: [{name, marker}]}: what is coloured and offered, for every
// script on the page) and `readonly`; an attribute `whole` makes it as high as its text. `script-change` {value} tells what was typed a moment after the last key,
// `script-word` {word} the word the caret stands on, `script-no-text` that mark() or icon() was asked for outside of the card's text, `script-copied` that copy()
// has. What the server sets while something is typed that it doesn't know yet is not taken: what is typed goes first.
// What fits at the caret is asked of `script-hint` (ScriptHintServlet), the one place that knows the language.
import { Annotation, Compartment, EditorSelection, EditorState, Prec, StateEffect, StateField } from '@codemirror/state';
import { drawSelection, EditorView, highlightActiveLine, highlightActiveLineGutter, highlightSpecialChars, keymap, lineNumbers, showTooltip, tooltips } from '@codemirror/view';
import { bracketMatching, HighlightStyle, indentOnInput, indentUnit, StreamLanguage, syntaxHighlighting, syntaxTree } from '@codemirror/language';
import { defaultKeymap, history, historyField, historyKeymap, indentWithTab } from '@codemirror/commands';
import { acceptCompletion, autocompletion, closeBrackets, closeBracketsKeymap, completionKeymap, pickedCompletion, startCompletion } from '@codemirror/autocomplete';
import { lintGutter, lintKeymap, setDiagnostics } from '@codemirror/lint';
import { tags } from '@lezer/highlight';
import { marked } from './vtes-marks.js';

const DELAY = 15;
const REST = 250;
const ASK = 40;
const PATIENCE = 3000;
const KEPT = 8;
const LONG = 180;
const FROM_SERVER = Annotation.define();
const WORD = /[A-Za-z_][A-Za-z_0-9]*/;

// the scripts that were on the page, by their keys: {state, place, unsent}
const kept = new Map();
// the words of the language as the server sent them last, and the elements that want them
let vocabulary = { keywords: [], words: [], icons: [] };
const fields = new Set();

// what is at a place of a script, asked one at a time; of the questions that come meanwhile only the last is asked. Null when it can't be said.
const hints = {
  busy: false,
  ask(doc, at) {
    if (this.last && this.last.doc === doc && this.last.at === at) return this.last.answer;
    const q = this.last = { doc, at };
    q.answer = new Promise(done => { q.done = done; });
    if (this.busy) {
      if (this.next) this.next.done(null);
      this.next = q;
    } else {
      this.send(q);
    }
    return q.answer;
  },
  async send(q) {
    this.busy = true;
    let answer = null;
    try {
      const r = await fetch(new URL('script-hint?at=' + q.at, document.baseURI), { method: 'POST', body: q.doc.toString(), signal: AbortSignal.timeout(PATIENCE) });
      answer = r.ok ? await r.json() : null;
    } catch (e) {
      // no hint, then
    }
    if (!answer && this.last === q) this.last = null;
    q.done(answer);
    this.busy = false;
    const n = this.next;
    this.next = null;
    if (n) this.send(n);
  },
};

// the call the caret is in, shown over its line: {hint, from, to} with the word it was asked for, null for none. It goes as soon as something else than
// that word is written or the caret leaves it, until the answer for the new place is there.
const sign = StateEffect.define();
const signs = StateField.define({
  create: () => null,
  update(now, tr) {
    for (const e of tr.effects) if (e.is(sign)) return e.value;
    if (now && tr.docChanged) {
      let same = true;
      tr.changes.iterChanges((a, b, c, d, text) => { same = same && a >= now.from && b <= now.to && /^\w*$/.test(text.toString()); });
      if (!same) return null;
      now = { ...now, from: tr.changes.mapPos(now.from, -1), to: tr.changes.mapPos(now.to, 1) };
    }
    const at = tr.state.selection.main;
    return now && at.empty && at.head >= now.from && at.head <= now.to ? now : null;
  },
  provide: f => showTooltip.from(f, now => now && { pos: now.from, above: true, create: () => ({ dom: signature(now.hint.call) }) }),
});

function signature(call) {
  const part = (css, text) => Object.assign(document.createElement('span'), { className: css, textContent: text });
  const dom = document.createElement('div');
  dom.className = 'cm-sign';
  dom.setAttribute('role', 'tooltip');
  const line = document.createElement('div');
  line.className = 'cm-sign-call';
  line.append(call.word + '(');
  call.params.forEach((p, i) => {
    if (i) line.append(', ');
    line.append(part(['cm-sign-param', p.optional && 'optional', i === call.at && 'now'].filter(x => x).join(' '), p.name + (p.optional ? '?' : '')));
  });
  line.append(')');
  dom.append(line);
  const p = call.params[call.at];
  if (p) {
    const about = document.createElement('div');
    about.append(part('cm-sign-param now', p.name), ': ' + p.means + (p.optional ? ', can be left out' : '') + (p.doc ? '. ' + p.doc : ''));
    dom.append(about);
  }
  if (call.doc && !(p && p.doc)) {
    dom.append(Object.assign(document.createElement('div'), { className: 'cm-sign-doc', textContent: call.doc.length > LONG ? call.doc.slice(0, LONG).replace(/\s\S*$/, '') + '\u2026' : call.doc }));
  }
  return dom;
}

// how far what is offered may be typed on before it is asked for anew, by the way it begins
const goesOn = typed => typed[0] === '"' ? /^"[^"\n]*"?$/ : typed[0] === '#' ? /^#\w*$/ : typed[0] === '[' ? /^\[\w*\]?$/ : /^\w*$/;

const NEAR = { WORD: 9, NAME: 6, CONSTANT: 3, VALUE: 0 };
const LOOKS = { WORD: 'constant', NAME: 'variable', CONSTANT: 'constant', VALUE: 'function' };

// a proposal of the server; a call gets its brackets, with the caret in them
function proposal(fit, i) {
  const call = fit.text.endsWith('(');
  const label = call ? fit.text.slice(0, -1) : fit.text;
  return { label, detail: call ? '(\u2026)' : undefined, type: LOOKS[fit.from], info: fit.doc || undefined, boost: NEAR[fit.from], sortText: String(i).padStart(5, '0'), apply: call ? open(label) : undefined };
}

const open = label => (view, c, from, to) => {
  const has = view.state.sliceDoc(to, to + 1) === '(';
  view.dispatch({ changes: { from, to, insert: has ? label : label + '()' }, selection: EditorSelection.cursor(from + label.length + 1), annotations: pickedCompletion.of(c), userEvent: 'input.complete' });
  setTimeout(() => startCompletion(view));
};

// a parameter by its name
const named = p => ({
  label: p.name + ':', detail: p.means, info: p.doc || undefined, type: 'property', boost: -5,
  apply: (view, c, from, to) => {
    view.dispatch({ changes: { from, to, insert: p.name + ': ' }, selection: EditorSelection.cursor(from + p.name.length + 2), annotations: pickedCompletion.of(c), userEvent: 'input.complete' });
    setTimeout(() => startCompletion(view));
  },
});

// the tokens of the language, line by line; `depth` counts the open braces for the indents
function language(keywords, known) {
  return StreamLanguage.define({
    startState: () => ({ text: false, comment: false, depth: 0, dot: false }),
    copyState: s => ({ ...s }),
    token(stream, s) {
      if (s.text) {
        if (stream.skipTo('"""')) {
          stream.match('"""');
          s.text = false;
        } else {
          stream.skipToEnd();
        }
        return 'string';
      }
      if (s.comment) {
        if (stream.skipTo('*/')) {
          stream.match('*/');
          s.comment = false;
        } else {
          stream.skipToEnd();
        }
        return 'comment';
      }
      if (stream.eatSpace()) return null;
      const dot = s.dot;
      s.dot = false;
      if (stream.match('//')) {
        stream.skipToEnd();
        return 'comment';
      }
      if (stream.match('/*')) {
        s.comment = true;
        return 'comment';
      }
      if (stream.match('"""')) {
        s.text = true;
        return 'string';
      }
      if (stream.match(/^"(?:[^"\\]|\\.)*"?/)) return 'string';
      if (stream.match(/^\[[A-Za-z][A-Za-z ]*\]/)) return 'atom';
      if (stream.match(/^\d+/)) return 'number';
      if (stream.match(/^#[A-Za-z_]\w*/)) return 'atom';
      if (stream.match(WORD)) {
        const word = stream.current();
        if (!dot && keywords.has(word) && !stream.match(/^\s*[(:]/, false)) return 'keyword';
        return known.has(word) ? 'variableName.function' : 'variableName';
      }
      const c = stream.next();
      if (c === '{') s.depth++;
      if (c === '}') s.depth = Math.max(0, s.depth - 1);
      s.dot = c === '.';
      return null;
    },
    indent: (s, after, cx) => s.text || s.comment ? null : cx.unit * Math.max(0, s.depth - (/^\s*\}/.test(after) ? 1 : 0)),
    languageData: { commentTokens: { line: '//' }, indentOnInput: /^\s*\}$/, closeBrackets: { brackets: ['(', '[', '{', '"'] } },
  });
}

const colours = HighlightStyle.define([
  { tag: tags.keyword, color: 'var(--script-keyword)', fontWeight: '600' },
  { tag: tags.function(tags.variableName), color: 'var(--script-word)' },
  { tag: tags.string, color: 'var(--script-text)' },
  { tag: tags.comment, color: 'var(--lumo-tertiary-text-color)', fontStyle: 'italic' },
  { tag: tags.number, color: 'var(--script-number)' },
  { tag: tags.atom, color: 'var(--script-number)' },
]);

const theme = EditorView.theme({
  '&': { height: '100%', color: 'var(--lumo-body-text-color)', backgroundColor: 'transparent', fontSize: '13px' },
  '&.cm-focused': { outline: 'none' },
  '.cm-scroller': { fontFamily: 'ui-monospace, Menlo, Consolas, monospace', lineHeight: '19px' },
  '.cm-content': { caretColor: 'var(--lumo-body-text-color)', padding: '8px 0' },
  '.cm-cursor': { borderLeftColor: 'var(--lumo-body-text-color)' },
  '.cm-gutters': { background: 'linear-gradient(var(--lumo-contrast-5pct), var(--lumo-contrast-5pct)), var(--lumo-base-color)', color: 'var(--lumo-tertiary-text-color)', border: 'none' },
  '.cm-activeLine, .cm-activeLineGutter': { backgroundColor: 'var(--lumo-contrast-5pct)' },
  '&.cm-focused > .cm-scroller > .cm-selectionLayer .cm-selectionBackground, .cm-selectionBackground': { backgroundColor: 'var(--lumo-primary-color-50pct)' },
  '&.cm-focused .cm-matchingBracket': { backgroundColor: 'var(--lumo-primary-color-10pct)', outline: '1px solid var(--lumo-primary-color-50pct)' },
  '.cm-tooltip': { backgroundColor: 'var(--lumo-base-color)', color: 'var(--lumo-body-text-color)', border: '1px solid var(--lumo-contrast-20pct)', borderRadius: 'var(--lumo-border-radius-m)',
    maxWidth: 'min(34em, 90vw)' },
  '.cm-tooltip.cm-completionInfo': { padding: '6px 10px', whiteSpace: 'pre-wrap' },
  '.cm-tooltip.cm-tooltip-autocomplete > ul > li[aria-selected]': { backgroundColor: 'var(--lumo-primary-color)', color: 'var(--lumo-primary-contrast-color)' },
  '.cm-tooltip.cm-sign': { padding: '4px 8px', fontSize: '12px', lineHeight: '17px', boxShadow: 'var(--lumo-box-shadow-s)' },
  '.cm-sign-call': { fontFamily: 'ui-monospace, Menlo, Consolas, monospace' },
  '.cm-sign-param.optional': { fontStyle: 'italic', opacity: 0.75 },
  '.cm-sign-param.now': { fontWeight: '700', color: 'var(--lumo-primary-text-color)', opacity: 1, textDecoration: 'underline', textUnderlineOffset: '2px' },
  '.cm-sign-doc': { color: 'var(--lumo-secondary-text-color)' },
  '.cm-completionDetail': { fontStyle: 'normal', opacity: 0.7 },
});

class VtesScript extends HTMLElement {
  constructor() {
    super();
    const root = this.attachShadow({ mode: 'open' });
    root.innerHTML = `<style>
      :host { display: block; position: relative; box-sizing: border-box; min-height: 8em; border: 1px solid var(--lumo-contrast-20pct); border-radius: var(--lumo-border-radius-m);
        overflow: hidden; background: var(--lumo-base-color);
        --script-keyword: var(--lumo-primary-text-color); --script-word: light-dark(#7a3e9d, #d2a8ff); --script-text: var(--lumo-success-text-color);
        --script-number: light-dark(#9a5b00, #ffb86b); }
      :host(:focus-within) { border-color: var(--lumo-primary-color-50pct); }
      .all { position: absolute; inset: 0; }
      :host([whole]) { min-height: 0; }
      :host([whole]) .all { position: static; }
    </style><div class="all"></div>`;
    this.language = new Compartment();
    this.locked = new Compartment();
    this.timer = 0;
    this.rest = 0;
    this.fixed = false;
    // what is offered lies over the whole page, where no part of it cuts it off
    this.over = document.createElement('div');
    this.over.className = 'vtes-script-over';
    this.over.style.cssText = 'position: fixed; top: 0; left: 0; z-index: 300;';
    this.over.attachShadow({ mode: 'open' }).append(document.createElement('div'));
    this.show(this.state(''));
    fields.add(this);
  }

  extensions() {
    const words = this.language.of(this.coloured());
    return [lineNumbers(), this.fixed ? [] : [lintGutter(), highlightActiveLineGutter(), highlightActiveLine()], highlightSpecialChars(), history(), drawSelection(), indentUnit.of('  '),
      EditorState.tabSize.of(2), indentOnInput(), bracketMatching(), closeBrackets(), syntaxHighlighting(colours), theme, words, this.locked.of(this.lock()), signs, tooltips({ parent: this.over.shadowRoot.firstChild }),
      autocompletion({ override: [c => this.complete(c)], maxRenderedOptions: 60 }),
      Prec.high(keymap.of([['Mod-b', '[B]', '[b]'], ['Mod-i', '[I]', '[i]']].map(([key, open, close]) => ({ key, run: () => (this.mark(open, close), true), preventDefault: true })))),
      keymap.of([...closeBracketsKeymap, ...completionKeymap, { key: 'Tab', run: acceptCompletion }, { key: 'Escape', run: () => this.unsign() },
        ...lintKeymap, ...historyKeymap, ...defaultKeymap, indentWithTab]),
      EditorView.contentAttributes.of({ 'aria-label': 'Script', spellcheck: 'false', autocapitalize: 'off', autocorrect: 'off' }),
      Prec.lowest(EditorView.updateListener.of(u => this.updated(u)))];
  }

  state(doc) { return EditorState.create({ doc, extensions: this.extensions() }); }

  // a script that is only read can still be selected and copied with the keyboard
  lock() { return this.fixed ? [EditorState.readOnly.of(true), EditorView.editable.of(false), EditorView.contentAttributes.of({ tabindex: '0' })] : []; }

  coloured() { return language(new Set(vocabulary.keywords), new Set(vocabulary.words.map(x => x.name))); }

  show(state) {
    this.view = new EditorView({ parent: this.shadowRoot.querySelector('.all'), root: this.shadowRoot, state });
    this.over.shadowRoot.adoptedStyleSheets = this.shadowRoot.adoptedStyleSheets; // the editor writes its styles there
    document.body.append(this.over);
    this.view.contentDOM.addEventListener('blur', () => {
      this.tell();
      if (!this.gone && this.view.state.field(signs)) this.view.dispatch({ effects: sign.of(null) });
    });
    this.view.contentDOM.addEventListener('focus', () => this.sign());
    this.view.scrollDOM.addEventListener('scroll', () => { const d = this.view.scrollDOM; if (d.clientHeight) this.place = [d.scrollLeft, d.scrollTop]; }, { passive: true });
  }

  // the text named by the key; `sent` that the server has written it, which goes before what is here
  restore(key, text, sent) {
    if (key === this.key) {
      if (sent) this.value = text;
      return;
    }
    if (this.key != null) this.leave();
    this.key = key;
    const was = kept.get(key);
    this.view.setState(was ? EditorState.fromJSON(was.state, { extensions: this.extensions() }, { history: historyField }) : this.state(text.replace(/\r\n?/g, '\n')));
    if (was && was.unsent) {
      this.timer = setTimeout(() => this.tell(), DELAY);
    } else {
      this.value = text;
    }
    this.marks = this.marked;
    this.back(was ? was.place : [0, 0]);
  }

  leave() {
    if (this.key == null || this.fixed) return;
    kept.delete(this.key);
    kept.set(this.key, { state: this.view.state.toJSON({ history: historyField }), place: this.place || [0, 0], unsent: !!this.timer });
    if (kept.size > KEPT) kept.delete(kept.keys().next().value);
  }

  // scrolls to where it was, once there is something to scroll
  back(place) {
    this.soon(() => {
      this.view.requestMeasure();
      requestAnimationFrame(() => { this.view.scrollDOM.scrollTo(...place); });
    });
  }

  // when it is on the screen: a tab that is chosen is shown a moment after what is done in it
  soon(does, left = 60) {
    if (this.isConnected && this.offsetParent) does();
    else if (left) requestAnimationFrame(() => this.soon(does, left - 1));
  }

  connectedCallback() {
    fields.add(this);
    if (this.gone) {
      this.gone = false;
      this.show(this.view.state);
    }
    this.view.requestMeasure();
    if (this.place) this.back(this.place);
  }

  // the editor listens to the window and the document: it goes with the element, unless that is only moved
  disconnectedCallback() {
    this.leave();
    setTimeout(() => {
      if (!this.isConnected && !this.gone) {
        this.gone = true;
        fields.delete(this);
        clearTimeout(this.rest);
        clearTimeout(this.asking);
        this.view.destroy();
        this.over.remove();
      }
    });
  }

  updated(u) {
    if (u.docChanged && !u.transactions.some(t => t.annotation(FROM_SERVER))) {
      clearTimeout(this.timer);
      this.timer = setTimeout(() => this.tell(), DELAY);
    }
    if (u.selectionSet && this.view.hasFocus) {
      clearTimeout(this.rest);
      this.rest = setTimeout(() => this.word(), REST);
    }
    if ((u.docChanged || u.selectionSet) && !this.fixed) {
      clearTimeout(this.asking);
      this.asking = setTimeout(() => this.sign(), ASK);
    }
  }

  set value(v) {
    const now = this.value;
    const to = v == null ? '' : v.replace(/\r\n?/g, '\n');
    if (this.timer || to === now) return; // what is typed here goes first
    let from = 0;
    while (from < now.length && from < to.length && now[from] === to[from]) from++;
    let end = 0;
    while (end < now.length - from && end < to.length - from && now[now.length - 1 - end] === to[to.length - 1 - end]) end++;
    this.view.dispatch({ changes: { from, to: now.length - end, insert: to.slice(from, to.length - end) }, annotations: FROM_SERVER.of(true) });
    this.marks = this.marked; // they may have come before their text
  }
  get value() { return this.view.state.doc.toString(); }

  set marks(json) {
    this.marked = json;
    const doc = this.view.state.doc;
    const all = (json ? JSON.parse(json) : []).map(m => {
      const line = doc.line(Math.max(1, Math.min(m.line, doc.lines)));
      const from = Math.min(line.to, line.from + Math.max(0, m.column - 1));
      const word = line.text.slice(from - line.from).match(/^\w+/);
      return { from, to: word ? from + word[0].length : Math.min(line.to, from + 1), severity: m.error ? 'error' : 'warning', message: m.text };
    });
    this.view.dispatch(setDiagnostics(this.view.state, all));
  }

  set words(json) {
    vocabulary = JSON.parse(json);
    for (const f of fields) f.view.dispatch({ effects: f.language.reconfigure(f.coloured()) });
  }

  set readonly(on) {
    this.fixed = !!on;
    this.view.setState(this.state(this.value));
  }

  // shows how the call around the caret goes, or nothing when it is in none
  async sign() {
    const { doc, selection } = this.view.state;
    const at = selection.main.head;
    const inCall = this.view.hasFocus && selection.main.empty && inBrackets(doc.sliceString(Math.max(0, at - 2000), at));
    const hint = inCall ? await hints.ask(doc, at) : null;
    if (inCall && (this.view.state.doc !== doc || this.view.state.selection.main.head !== at || !this.view.hasFocus)) return; // another question is on its way
    const call = hint && hint.call && hint.call.params.length ? hint.call : null;
    if (!call || call.word !== this.unsigned) this.unsigned = null;
    const now = this.view.state.field(signs);
    if (!call || this.unsigned) {
      if (now) this.view.dispatch({ effects: sign.of(null) });
    } else {
      this.view.dispatch({ effects: sign.of({ hint, from: hint.from, to: hint.to }) });
    }
  }

  // takes it away until the caret is in another call; false when there was none
  unsign() {
    const now = this.view.state.field(signs);
    if (!now) return false;
    this.unsigned = now.hint.call.word;
    this.view.dispatch({ effects: sign.of(null) });
    return true;
  }

  async complete(c) {
    if (this.fixed) return null;
    const line = c.state.doc.lineAt(c.pos);
    const before = line.text.slice(0, c.pos - line.from);
    const text = this.text();
    if (text && c.pos >= text.from && c.pos <= text.to) {
      const icon = before.match(/\[[A-Za-z ]*$/);
      return icon && { from: c.pos - icon[0].length, to: c.pos + (line.text.slice(before.length).match(/^\]/) ? 1 : 0), validFor: /^\[[A-Za-z ]*\]?$/,
        options: vocabulary.icons.map((x, i) => ({ label: x.marker, detail: x.name, type: 'constant', sortText: String(i).padStart(3, '0') })) };
    }
    if (!c.explicit && (!before.trim() || /[{})]\s*$|\/\//.test(before))) return null;
    const hint = await hints.ask(c.state.doc, c.pos);
    if (c.aborted) return null;
    if (!hint) return this.known(c, c.matchBefore(/\w*/).from, []);
    if (hint.kind === 'COMMENT' || hint.kind === 'TEXT') return null;
    const names = hint.fits.map(proposal);
    if (hint.kind === 'OTHER') return this.known(c, hint.from, names);
    const typed = c.state.sliceDoc(hint.from, c.pos);
    if (hint.kind === 'ARGUMENT') {
      if (/[(,]\s*$/.test(c.state.sliceDoc(Math.max(0, hint.from - 200), hint.from))) names.push(...hint.call.params.filter(p => p.unused).map(named));
      if (!hint.fits.length && typed.length > 1) names.push(...this.known(c, hint.from, []).options);
    }
    // a text whose end is not typed yet reaches over what follows it: only the word goes
    const open = typed[0] === '"' && !/^"[^"\n]*"$/.test(c.state.sliceDoc(hint.from, hint.to));
    const to = open ? c.pos + line.text.slice(before.length).match(/^\w*/)[0].length : hint.to;
    return names.length ? { from: hint.from, to, options: names, validFor: goesOn(typed) } : hint.kind === 'PROPERTY' ? this.known(c, hint.from, []) : null;
  }

  // the words of the language that may stand there, whatever the place is
  known(c, from, first) {
    const property = c.state.sliceDoc(from - 1, from) === '.';
    if (c.pos - from < 2 && !property && !c.explicit) return null;
    return { from, validFor: /^\w*$/, options: [...first, ...(property ? [] : vocabulary.keywords.map(k => ({ label: k, type: 'keyword', boost: 1 }))),
      ...vocabulary.words.filter(x => property === (x.kind === 'property')).map(x => ({ label: x.name, type: x.kind, detail: x.sign, info: x.doc || undefined }))] };
  }

  // what is selected, or everything
  async copy() {
    const { from, to } = this.view.state.selection.main;
    const all = from === to;
    const text = all ? this.value : this.view.state.sliceDoc(from, to);
    try {
      await navigator.clipboard.writeText(text);
    } catch (e) { // not over plain http
      const t = Object.assign(document.createElement('textarea'), { value: text });
      document.body.append(t);
      t.select();
      document.execCommand('copy');
      t.remove();
    }
    this.dispatchEvent(new CustomEvent('script-copied', { detail: { all } }));
  }

  tell() {
    if (!this.timer) return;
    clearTimeout(this.timer);
    this.timer = 0;
    this.dispatchEvent(new CustomEvent('script-change', { detail: { value: this.value } }));
  }

  // the word the caret stands on, for the help beside the script
  word() {
    const at = this.view.state.selection.main.head;
    const w = this.view.state.wordAt(at);
    const word = w ? this.view.state.sliceDoc(w.from, w.to) : '';
    if (word && word !== this.last) {
      this.last = word;
      this.dispatchEvent(new CustomEvent('script-word', { detail: { word } }));
    }
  }

  // where the card's rules may stand: {from, to, traits: {from, to}}, or null when the script has no card
  body() {
    const doc = this.value;
    let depth = 0, from = -1, to = -1, traits = null, last = '';
    for (const m of doc.matchAll(/"""[^]*?(?:"""|$)|"(?:[^"\\\n]|\\.)*"?|\/\/.*|\/\*[^]*?(?:\*\/|$)|[{}]|\w+/g)) {
      const t = m[0];
      if (t[0] === '/') continue;
      if (t === '{') {
        depth++;
        if (depth === 1 && from < 0) from = m.index + 1;
      } else if (t === '}') {
        depth--;
        if (depth === 1 && traits && traits.to < 0) traits.to = m.index + 1;
        if (depth === 0) to = m.index;
      } else if (depth === 1 && t === 'traits' && !traits) {
        traits = { from: m.index, to: -1 };
      }
    }
    if (from < 0) return null;
    if (to < 0) to = Math.max(from, doc.lastIndexOf('}'));
    return { from, to, traits };
  }

  // puts text in the place of what is selected, before the word the caret stands in; before the card's last brace when
  // the caret is not among the card's rules
  insert(text) { this.soon(() => this.put(text)); }

  put(text) {
    const doc = this.value;
    const body = this.body();
    let { from, to } = this.view.state.selection.main;
    let before = '', after = '';
    const inTraits = body && body.traits && to > body.traits.from && (body.traits.to < 0 || from < body.traits.to);
    if (body && (from < body.from || to > body.to || inTraits)) {
      from = to = body.to;
      const line = doc.slice(doc.lastIndexOf('\n', to - 1) + 1, to);
      if (line.trim()) before = '\n';
      if (!text.endsWith('\n')) after = '\n';
    } else {
      if (from === to) while (/\w/.test(doc[from - 1] || '') && /\w/.test(doc[to] || '')) to = --from;
      if (/[\w)}]/.test(doc[from - 1] || '')) before = ' ';
      if (/\w/.test(doc[to] || '') && !text.endsWith('\n')) after = ' ';
    }
    // several lines stand a step in, as rules do; the first comes without it
    if (/\n\s/.test(text) && !/^\s/.test(text) && (before === '\n' || !before && (!from || doc[from - 1] === '\n'))) before += '  ';
    this.view.dispatch({ changes: { from, to, insert: before + text + after }, selection: EditorSelection.cursor(from + before.length + text.length), scrollIntoView: true, userEvent: 'input' });
    this.view.focus();
  }

  // what is between the quotes of the card's text: {from, to}, or null
  text() {
    const { traits } = this.body() || {};
    if (!traits) return null;
    const m = this.value.slice(0, traits.to < 0 ? undefined : traits.to).slice(traits.from)
      .match(/^(?:"""[^]*?(?:"""|$)|"(?:[^"\\\n]|\\.)*"|[^"])*?\btext\s*:\s*(?:"""([^]*?)(?:"""|$)|"((?:[^"\\\n]|\\.)*)")/);
    if (!m) return null;
    const inner = m[1] ?? m[2];
    const to = traits.from + m[0].length - (m[1] == null ? 1 : m[0].endsWith('"""') ? 3 : 0);
    return { from: to - inner.length, to };
  }

  // changes the card's text around what is selected: does({from, to}) with the text and the selection; no selection outside of the text is taken
  inText(does) {
    const t = this.text();
    const { from, to } = this.view.state.selection.main;
    if (!t || from < t.from || to > t.to) {
      this.dispatchEvent(new CustomEvent('script-no-text'));
      return;
    }
    this.view.dispatch({ ...does(this.value, from, to, t), scrollIntoView: true, userEvent: 'input' });
    this.view.focus();
  }

  // puts the marks around what is selected, or takes them off when they are there
  mark(open, close) {
    this.inText((doc, from, to, t) => {
      const m = marked(doc, from, to, open, close, t.from, t.to);
      return { changes: { from: m.from, to: m.to, insert: m.insert }, selection: EditorSelection.range(...m.select) };
    });
  }

  icon(marker) {
    this.inText((doc, from, to) => ({ changes: { from, to, insert: marker }, selection: EditorSelection.cursor(from + marker.length) }));
  }

  // puts the caret there and the line in sight
  goTo(line, column) { this.soon(() => this.reach(line, column)); }

  reach(line, column) {
    const l = this.view.state.doc.line(Math.max(1, Math.min(line, this.view.state.doc.lines)));
    const at = l.from + Math.max(0, Math.min(column - 1, l.length));
    this.view.dispatch({ selection: EditorSelection.cursor(at), effects: EditorView.scrollIntoView(at, { y: 'center' }) });
    this.view.focus();
  }
}

// whether a bracket is open at the end of a text, as far as that can be told without reading the language
function inBrackets(before) {
  let depth = 0;
  for (let i = before.length - 1; i >= 0; i--) {
    if (before[i] === ')') depth++;
    if (before[i] === '(' && --depth < 0) return true;
  }
  return false;
}
customElements.define('vtes-script', VtesScript);
