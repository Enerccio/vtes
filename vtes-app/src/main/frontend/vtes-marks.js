// The marks and icons of a card's text ([B]bold[b], [aus]), put into a text that is being written: the script (vtes-script.js) and the
// form's field (window.vtesMarks, for a <vaadin-text-area>).

// what a mark does to a text of which from..to is selected, and which has nothing to mark outside of least..most: {from, to, insert, select: [from, to]}.
// It goes around what is selected, or comes off when it is there.
export function marked(doc, from, to, open, close, least = 0, most = doc.length) {
  while (from < to && /\s/.test(doc[from])) from++;
  while (to > from && /\s/.test(doc[to - 1])) to--;
  if (to - from >= open.length + close.length && doc.startsWith(open, from) && doc.slice(to - close.length, to) === close) {
    const insert = doc.slice(from + open.length, to - close.length);
    return { from, to, insert, select: [from, from + insert.length] };
  }
  const insert = doc.slice(from, to);
  if (from - open.length >= least && to + close.length <= most && doc.slice(from - open.length, from) === open && doc.slice(to, to + close.length) === close) {
    return { from: from - open.length, to: to + close.length, insert, select: [from - open.length, to - open.length] };
  }
  return { from, to, insert: open + insert + close, select: [from + open.length, to + open.length] };
}

// as if it were typed: the field's own undo takes it back
function write(field, change) {
  const t = field.inputElement;
  t.focus();
  t.setSelectionRange(change.from, change.to);
  document.execCommand(change.insert ? 'insertText' : 'delete', false, change.insert);
  t.setSelectionRange(...change.select);
}

window.vtesMarks = {
  mark(field, open, close) {
    const t = field.inputElement;
    write(field, marked(t.value, t.selectionStart, t.selectionEnd, open, close));
  },
  icon(field, marker) {
    const { selectionStart: from, selectionEnd: to } = field.inputElement;
    write(field, { from, to, insert: marker, select: [from + marker.length, from + marker.length] });
  },
  // Ctrl or Cmd with a letter: keys is {b: ['[B]', '[b]']}
  keys(field, keys) {
    field.onkeydown = e => {
      const mark = (e.ctrlKey || e.metaKey) && !e.altKey && !e.shiftKey && keys[e.key.toLowerCase()];
      if (mark) {
        e.preventDefault();
        this.mark(field, ...mark);
      }
    };
  },
};
