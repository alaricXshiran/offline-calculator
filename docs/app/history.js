// History: every calculation finished with "=" is kept on this device (like HistoryPanel.kt).
// Saved in localStorage, which stays in this browser on this phone and is never sent anywhere.

const History = (() => {
  const STORAGE_KEY = 'acalc-history';
  const SETTING_KEY = 'acalc-save-history';
  const MAX_ITEMS = 500; // oldest ones drop off after this

  let items = load();    // newest first: { tokens: [...], result: '84', time: 1733456789000 }
  let onUse = () => {};  // app.js sets this: what to do when a calculation is tapped

  const panel = document.getElementById('history');
  const list = document.getElementById('history-list');
  const search = document.getElementById('history-search');
  const saveToggle = document.getElementById('history-save');

  // ----- Storage (try/catch: private browsing can block it, and the calculator must still work) -----
  function load() {
    try { return JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]'); } catch { return []; }
  }
  function persist() {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(items)); } catch { /* not saved, but still shown */ }
  }
  function isSaving() {
    try { return localStorage.getItem(SETTING_KEY) !== 'off'; } catch { return true; }
  }

  // Called by app.js after a successful "="
  function add(done) {
    if (!isSaving()) return;
    items.unshift({ tokens: done.tokens, result: done.result.toString(), time: Date.now() });
    if (items.length > MAX_ITEMS) items.length = MAX_ITEMS;
    persist();
  }

  // ----- Text for the screen and for sharing -----
  const expressionText = (item) => formatExpression(item.tokens.join(''));
  const resultText = (item) => { try { return formatResult(new D(item.result)); } catch { return item.result; } };
  const shareLine = (item) => `${expressionText(item)} = ${resultText(item)}`; // "12×(3+4) = 84"
  const allText = () => 'My calculations\n\n' + items.map(shareLine).join('\n');

  // "Today", "Yesterday", or a date like "4 Dec"
  function dayLabel(time) {
    const day = new Date(time).toDateString();
    const today = new Date();
    if (day === today.toDateString()) return 'Today';
    today.setDate(today.getDate() - 1);
    if (day === today.toDateString()) return 'Yesterday';
    return new Date(time).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
  }

  // ----- Drawing the list -----
  function draw() {
    const query = search.value.trim().toLowerCase();
    // Search matches what's on screen, so "1,234" and "1234" both work
    const shown = items.filter((item) => !query || shareLine(item).toLowerCase().includes(query)
      || shareLine(item).replace(/,/g, '').toLowerCase().includes(query));
    list.replaceChildren();
    if (!shown.length) {
      const empty = document.createElement('p');
      empty.className = 'history-empty';
      empty.textContent = items.length ? 'Nothing matches your search.' : "No calculations yet. Press = and they'll appear here.";
      list.append(empty);
      return;
    }
    let lastDay = null;
    for (const item of shown) {
      const label = dayLabel(item.time);
      if (label !== lastDay) { // a heading above each day's calculations
        const heading = document.createElement('h3');
        heading.textContent = label;
        list.append(heading);
        lastDay = label;
      }
      list.append(row(item));
    }
  }

  // One calculation: tap it to use it again; small buttons to copy, share or delete
  function row(item) {
    const div = document.createElement('div');
    div.className = 'history-row';
    const use = document.createElement('button');
    use.className = 'history-use';
    use.setAttribute('aria-label', 'Use ' + shareLine(item));
    const expression = document.createElement('span');
    expression.className = 'h-expression';
    expression.textContent = expressionText(item);
    const result = document.createElement('span');
    result.className = 'h-result';
    result.textContent = '= ' + resultText(item);
    const time = document.createElement('span');
    time.className = 'h-time';
    time.textContent = new Date(item.time).toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' });
    use.append(expression, result, time);
    use.addEventListener('click', () => { close(); onUse(item.tokens); });

    const actions = document.createElement('div');
    actions.className = 'history-actions';
    actions.append(
      smallButton('Copy', () => copy(shareLine(item))),
      smallButton('Share', () => share(shareLine(item))),
      smallButton('Delete', () => { items = items.filter((i) => i !== item); persist(); draw(); toast('Calculation deleted'); }),
    );
    div.append(use, actions);
    return div;
  }

  function smallButton(label, action) {
    const b = document.createElement('button');
    b.className = 'small';
    b.textContent = label;
    b.addEventListener('click', action);
    return b;
  }

  // ----- Copy, share, export -----
  async function copy(text) {
    try { await navigator.clipboard.writeText(text); toast('Copied'); } catch { toast("Couldn't copy"); }
  }
  // On iPhone and Android this opens the phone's share sheet (WhatsApp, Notes, …); on a computer it copies
  async function share(text) {
    if (navigator.share) {
      try { await navigator.share({ text }); } catch { /* the person closed the share sheet */ }
    } else {
      copy(text);
    }
  }
  // Downloads the whole history as a .txt file
  function exportFile() {
    const url = URL.createObjectURL(new Blob([allText()], { type: 'text/plain' }));
    const link = document.createElement('a');
    link.href = url;
    link.download = 'calculator-history.txt';
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  // A short message at the bottom of the screen
  let toastTimer;
  function toast(message) {
    const box = document.getElementById('toast');
    box.textContent = message;
    box.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => box.classList.remove('show'), 2000);
  }

  // ----- Opening and closing the panel -----
  function open() { search.value = ''; saveToggle.checked = isSaving(); draw(); panel.hidden = false; }
  function close() { panel.hidden = true; }

  document.getElementById('history-open').addEventListener('click', open);
  document.getElementById('history-close').addEventListener('click', close);
  search.addEventListener('input', draw);
  document.getElementById('history-share').addEventListener('click', () => (items.length ? share(allText()) : toast('No calculations yet')));
  document.getElementById('history-export').addEventListener('click', () => (items.length ? exportFile() : toast('No calculations yet')));
  document.getElementById('history-clear').addEventListener('click', () => {
    if (!items.length) return;
    // confirm() shows the phone's own "OK / Cancel" box
    if (confirm('Clear all history?\nThis removes every saved calculation from this device.')) {
      items = [];
      persist();
      draw();
      toast('History cleared');
    }
  });
  saveToggle.addEventListener('change', () => {
    try { localStorage.setItem(SETTING_KEY, saveToggle.checked ? 'on' : 'off'); } catch { /* can't remember it */ }
  });

  return {
    add,
    toast,
    get isOpen() { return !panel.hidden; },
    close,
    set onUse(fn) { onUse = fn; },
  };
})();
