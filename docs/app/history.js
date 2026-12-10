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
  // Keeps only entries with the right shape, so one damaged entry can't break the panel
  function load() {
    let saved;
    try { saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]'); } catch { return []; }
    if (!Array.isArray(saved)) return [];
    return saved.filter((item) => item && typeof item === 'object'
      && Array.isArray(item.tokens) && item.tokens.every((t) => typeof t === 'string')
      && typeof item.result === 'string' && Number.isFinite(item.time));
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
  // Worked out once per calculation and remembered, so searching 500 items stays fast
  const texts = new WeakMap();
  function textOf(item) {
    let t = texts.get(item);
    if (!t) {
      const expression = formatExpression(item.tokens.join(''));
      let result;
      try { result = formatResult(new D(item.result)); } catch { result = item.result; }
      const line = `${expression} = ${result}`; // "12×(3+4) = 84"
      t = { expression, result, line, search: line.toLowerCase(), searchNoCommas: line.replace(/,/g, '').toLowerCase() };
      texts.set(item, t);
    }
    return t;
  }
  const expressionText = (item) => textOf(item).expression;
  const resultText = (item) => textOf(item).result;
  const shareLine = (item) => textOf(item).line;
  const allText = () => 'My calculations\n\n' + items.map(shareLine).join('\n');

  // Date and time formatters, made once: making a new one for every row (toLocaleDateString)
  // took seconds for a long history on a slow phone
  const DATE = new Intl.DateTimeFormat(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
  const TIME = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit' });

  // "Today", "Yesterday", or a date like "4 Dec 2026"
  function dayLabel(time) {
    const day = new Date(time);
    const today = new Date();
    const sameDay = (a, b) => a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
    if (sameDay(day, today)) return 'Today';
    today.setDate(today.getDate() - 1);
    if (sameDay(day, today)) return 'Yesterday';
    return DATE.format(day);
  }

  // ----- Drawing the list -----
  function draw() {
    const query = search.value.trim().toLowerCase();
    // Search matches what's on screen, so "1,234" and "1234" both work
    const shown = items.filter((item) => !query || textOf(item).search.includes(query)
      || textOf(item).searchNoCommas.includes(query));
    list.replaceChildren();
    if (!shown.length) {
      const empty = document.createElement('p');
      empty.className = 'history-empty';
      empty.textContent = items.length ? 'Nothing matches your search.' : "No calculations yet. Press = and they'll appear here.";
      list.append(empty);
      return;
    }
    pending = shown;
    lastDay = null;
    drawMore();
  }

  // Long histories are drawn 50 rows at a time, the next 50 when you scroll near the end,
  // so opening the panel and searching stay quick even with 500 calculations
  const BATCH = 50;
  let pending = [];    // rows matching the search that aren't drawn yet
  let lastDay = null;  // the day heading the last drawn row was under
  function drawMore() {
    const batch = pending.slice(0, BATCH);
    pending = pending.slice(BATCH);
    for (const item of batch) {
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
  list.addEventListener('scroll', () => {
    if (pending.length && list.scrollTop + list.clientHeight > list.scrollHeight - 800) drawMore();
  }, { passive: true });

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
    time.textContent = TIME.format(item.time);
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
  // Downloads a file made on this device (nothing is uploaded)
  function download(text, fileName, type) {
    const url = URL.createObjectURL(new Blob([text], { type }));
    const link = document.createElement('a');
    link.href = url;
    link.download = fileName;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  // A spreadsheet file: Date, Time, Calculation, Answer (oldest first, like a list on paper).
  // The answer is a plain number (no thousands commas, normal minus) so spreadsheets can add it up.
  function csvText() {
    const cell = (text) => '"' + String(text).replace(/"/g, '""') + '"';
    const pad = (n) => String(n).padStart(2, '0');
    const rows = [...items].reverse().map((item) => {
      const t = new Date(item.time);
      const date = `${t.getFullYear()}-${pad(t.getMonth() + 1)}-${pad(t.getDate())}`;
      const time = `${pad(t.getHours())}:${pad(t.getMinutes())}`;
      const answer = resultText(item).replace(/,/g, '').replace(/−/g, '-');
      return [date, time, cell(expressionText(item)), answer].join(',');
    });
    // \uFEFF at the start tells Excel the file is UTF-8, so × ÷ − show properly
    return '\uFEFF' + ['Date,Time,Calculation,Answer', ...rows].join('\r\n') + '\r\n';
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
  document.getElementById('history-export').addEventListener('click', () => (items.length
    ? download(allText(), 'calculator-history.txt', 'text/plain') : toast('No calculations yet')));
  document.getElementById('history-export-csv').addEventListener('click', () => (items.length
    ? download(csvText(), 'calculator-history.csv', 'text/csv') : toast('No calculations yet')));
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
