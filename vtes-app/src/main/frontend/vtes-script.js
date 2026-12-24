// <vtes-script>: the text of a card script, in CodeMirror. The server sets `value` (without taking the caret away), `marks`
// ([{line, column, error, text}]), `words` ({keywords: [name], words: [{name, kind, sign, doc}]}: what is coloured and offered while typing) and
// `readonly`; `script-change` {value} tells what was typed a moment after the last key, `script-word` {word} the word the caret stands on,
// `script-no-text` that mark() or icon() was asked for outside of the card's text. What
// the server sets while something is typed that it doesn't know yet is not taken: what is typed goes first.
import { Annotation, Compartment, EditorSelection, EditorState, Prec } from '@codemirror/state';
import { drawSelection, EditorView, highlightActiveLine, highlightActiveLineGutter, highlightSpecialChars, keymap, lineNumbers } from '@codemirror/view';
import { bracketMatching, HighlightStyle, indentOnInput, indentUnit, StreamLanguage, syntaxHighlighting, syntaxTree } from '@codemirror/language';
import { defaultKeymap, history, historyKeymap, indentWithTab } from '@codemirror/commands';
import { autocompletion, closeBrackets, closeBracketsKeymap, completionKeymap } from '@codemirror/autocomplete';
import { lintGutter, lintKeymap, setDiagnostics } from '@codemirror/lint';
import { tags } from '@lezer/highlight';

const DELAY = 15;
const REST = 250;
const FROM_SERVER = Annotation.define();
const WORD = /[A-Za-z_][A-Za-z_0-9]*/;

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
  '.cm-gutters': { backgroundColor: 'var(--lumo-contrast-5pct)', color: 'var(--lumo-tertiary-text-color)', border: 'none' },
  '.cm-activeLine, .cm-activeLineGutter': { backgroundColor: 'var(--lumo-contrast-5pct)' },
  '&.cm-focused > .cm-scroller > .cm-selectionLayer .cm-selectionBackground, .cm-selectionBackground': { backgroundColor: 'var(--lumo-primary-color-50pct)' },
  '&.cm-focused .cm-matchingBracket': { backgroundColor: 'var(--lumo-primary-color-10pct)', outline: '1px solid var(--lumo-primary-color-50pct)' },
  '.cm-tooltip': { backgroundColor: 'var(--lumo-base-color)', color: 'var(--lumo-body-text-color)', border: '1px solid var(--lumo-contrast-20pct)', borderRadius: 'var(--lumo-border-radius-m)',
    maxWidth: 'min(34em, 90vw)' },
  '.cm-tooltip.cm-completionInfo': { padding: '6px 10px', whiteSpace: 'pre-wrap' },
  '.cm-tooltip.cm-tooltip-autocomplete > ul > li[aria-selected]': { backgroundColor: 'var(--lumo-primary-color)', color: 'var(--lumo-primary-contrast-color)' },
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
    </style><div class="all"></div>`;
    this.language = new Compartment();
    this.locked = new Compartment();
    this.timer = 0;
    this.rest = 0;
    this.known = [];
    this.show(EditorState.create({
      extensions: [lineNumbers(), lintGutter(), highlightActiveLineGutter(), highlightActiveLine(), highlightSpecialChars(), history(), drawSelection(), indentUnit.of('  '), EditorState.tabSize.of(2),
        indentOnInput(), bracketMatching(), closeBrackets(), syntaxHighlighting(colours), theme, this.language.of(language(new Set(), new Set())), this.locked.of([]),
        autocompletion({ override: [c => this.complete(c)], maxRenderedOptions: 60 }),
        Prec.high(keymap.of([['Mod-b', '[B]', '[b]'], ['Mod-i', '[I]', '[i]']].map(([key, open, close]) => ({ key, run: () => (this.mark(open, close), true), preventDefault: true })))),
        keymap.of([...closeBracketsKeymap, ...completionKeymap, ...lintKeymap, ...historyKeymap, ...defaultKeymap, indentWithTab]),
        EditorView.contentAttributes.of({ 'aria-label': 'Script', spellcheck: 'false', autocapitalize: 'off', autocorrect: 'off' }),
        Prec.lowest(EditorView.updateListener.of(u => this.updated(u)))],
    }));
  }

  show(state) {
    this.view = new EditorView({ parent: this.shadowRoot.querySelector('.all'), root: this.shadowRoot, state });
    this.view.contentDOM.addEventListener('blur', () => this.tell());
  }

  connectedCallback() {
    if (this.gone) {
      this.gone = false;
      this.show(this.view.state);
    }
    this.view.requestMeasure();
  }

  // the editor listens to the window and the document: it goes with the element, unless that is only moved
  disconnectedCallback() {
    setTimeout(() => {
      if (!this.isConnected && !this.gone) {
        this.gone = true;
        clearTimeout(this.rest);
        this.view.destroy();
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
    const w = JSON.parse(json);
    this.known = [...w.keywords.map(k => ({ label: k, type: 'keyword', boost: 1 })),
      ...w.words.map(x => ({ label: x.name, type: x.kind, detail: x.sign, info: x.doc || undefined }))];
    this.view.dispatch({ effects: this.language.reconfigure(language(new Set(w.keywords), new Set(w.words.map(x => x.name)))) });
  }

  set readonly(on) {
    this.view.dispatch({ effects: this.locked.reconfigure(on ? [EditorState.readOnly.of(true), EditorView.editable.of(false)] : []) });
  }

  complete(c) {
    const word = c.matchBefore(/\w+/);
    if (!word && !c.explicit) return null;
    const line = c.state.doc.lineAt(c.pos).text.slice(0, c.pos - c.state.doc.lineAt(c.pos).from);
    if (/string|comment/.test(syntaxTree(c.state).resolveInner(c.pos, -1).name)) return null;
    const before = line.slice(0, word ? word.from - c.state.doc.lineAt(c.pos).from : line.length);
    const property = /\.\s*$/.test(before);
    if (word && word.text.length < 2 && !property && !c.explicit) return null;
    return { from: word ? word.from : c.pos, options: this.known.filter(k => property === (k.type === 'property')), validFor: /^\w*$/ };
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
  insert(text) {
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
      while (from < to && /\s/.test(doc[from])) from++;
      while (to > from && /\s/.test(doc[to - 1])) to--;
      const inside = to - from >= open.length + close.length && doc.startsWith(open, from) && doc.slice(to - close.length, to) === close;
      if (inside) {
        const text = doc.slice(from + open.length, to - close.length);
        return { changes: { from, to, insert: text }, selection: EditorSelection.range(from, from + text.length) };
      }
      if (from - open.length >= t.from && doc.slice(from - open.length, from) === open && doc.slice(to, to + close.length) === close) {
        return { changes: [{ from: from - open.length, to: from }, { from: to, to: to + close.length }], selection: EditorSelection.range(from - open.length, to - open.length) };
      }
      return { changes: [{ from, insert: open }, { from: to, insert: close }], selection: EditorSelection.range(from + open.length, to + open.length) };
    });
  }

  icon(marker) {
    this.inText((doc, from, to) => ({ changes: { from, to, insert: marker }, selection: EditorSelection.cursor(from + marker.length) }));
  }

  // puts the caret there and the line in sight
  goTo(line, column) {
    const l = this.view.state.doc.line(Math.max(1, Math.min(line, this.view.state.doc.lines)));
    const at = l.from + Math.max(0, Math.min(column - 1, l.length));
    this.view.dispatch({ selection: EditorSelection.cursor(at), effects: EditorView.scrollIntoView(at, { y: 'center' }) });
    this.view.focus();
  }
}
customElements.define('vtes-script', VtesScript);
