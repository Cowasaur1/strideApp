/* Workout history is a read-only view of one named profile at a time. */
(function () {
  'use strict';

  const button = document.getElementById('btnHistory');
  const panel = document.createElement('section');
  panel.id = 'historyPanel';
  panel.hidden = true;
  panel.setAttribute('role', 'dialog');
  panel.setAttribute('aria-label', 'Workout history');
  panel.innerHTML =
    '<header><h1>Workout history</h1><button type="button" id="historyClose">Back</button></header>' +
    '<div class="historyBody"><nav aria-label="Profiles"></nav>' +
    '<main><div class="historyTotals"></div><div class="historyList"></div></main></div>';
  button.parentNode.appendChild(panel);

  const profiles = panel.querySelector('nav');
  const totals = panel.querySelector('.historyTotals');
  const list = panel.querySelector('.historyList');
  const closeButton = panel.querySelector('#historyClose');
  let selectedId = '';
  let clock24 = true;

  function add(parent, tag, text, className) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    parent.appendChild(node);
    return node;
  }

  function close() {
    panel.hidden = true;
    profiles.textContent = '';
    totals.textContent = '';
    list.textContent = '';
    button.focus();
  }

  function dateLabel(startedAt) {
    if (!startedAt) return 'Date unavailable';
    const date = new Date(startedAt);
    if (isNaN(date.getTime())) return 'Date unavailable';
    const day = date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
    const time = date.toLocaleTimeString('en-US', {
      hour: 'numeric', minute: '2-digit', hour12: !clock24
    });
    return day + ' · ' + time;
  }

  function distance(metres) {
    return STRIDE.dist(metres) + ' ' + STRIDE.distUnit();
  }

  function speed(kph) {
    return STRIDE.spd(kph) + ' ' + STRIDE.spdUnit();
  }

  function showTotals(walks) {
    const sum = { elapsed: 0, distance: 0, calories: 0 };
    walks.forEach(walk => {
      sum.elapsed += walk.elapsed;
      sum.distance += walk.distance;
      sum.calories += walk.calories;
    });
    const metrics = [
      ['Workouts', STRIDE.nf(walks.length)],
      ['Total time', STRIDE.mmss(sum.elapsed)],
      ['Distance', distance(sum.distance)],
      ['Calories', STRIDE.nf(sum.calories) + ' kcal']
    ];
    metrics.forEach(metric => {
      const block = add(totals, 'div');
      add(block, 'span', metric[0]);
      add(block, 'strong', metric[1]);
    });
  }

  function showWalks(walks) {
    if (!walks.length) {
      add(list, 'p', 'No saved workouts yet.', 'historyEmpty');
      add(list, 'p', 'STRIDE saves completed workouts of at least 3 minutes and ' +
        (STRIDE.isImperial() ? '0.19 miles.' : '300 meters.'), 'historyHint');
      return;
    }
    showTotals(walks);
    const table = add(list, 'table');
    const headings = add(add(table, 'thead'), 'tr');
    ['Workout', 'Time', 'Distance', 'Calories', 'Avg speed', 'Avg pulse'].forEach(label => {
      add(headings, 'th', label).scope = 'col';
    });
    const body = add(table, 'tbody');
    walks.forEach(walk => {
      const row = add(body, 'tr');
      const title = add(row, 'td');
      add(title, 'strong', walk.plan || 'Casual');
      add(title, 'span', dateLabel(walk.startedAt));
      add(row, 'td', STRIDE.mmss(walk.elapsed));
      add(row, 'td', distance(walk.distance));
      add(row, 'td', STRIDE.nf(walk.calories) + ' kcal');
      add(row, 'td', speed(walk.avgSpeed));
      add(row, 'td', walk.avgPulse > 0 ? walk.avgPulse + ' bpm' : '—');
    });
  }

  function select(person) {
    selectedId = person.id;
    Array.prototype.forEach.call(profiles.children, item => {
      item.setAttribute('aria-pressed', String(item.dataset.profile === person.id));
    });
    totals.textContent = '';
    list.textContent = '';
    list.scrollTop = 0;
    try {
      const walks = JSON.parse(Stride.historyJson(person.id));
      showWalks(walks);
    } catch (error) {
      add(list, 'p', 'Unable to read workout history. Try opening it again.', 'historyEmpty');
    }
  }

  function open() {
    const settings = JSON.parse(Stride.settingsJson());
    const people = settings.people || [];
    STRIDE.setUnits(settings.units);
    clock24 = settings.clock_24 !== false;
    panel.hidden = false;
    if (!people.length) {
      add(list, 'p', 'Add a profile in Settings to save your workouts.', 'historyEmpty');
      return;
    }
    people.forEach(person => {
      const item = add(profiles, 'button', person.name);
      item.dataset.profile = person.id;
      STRIDE.tap(item, () => select(person));
    });
    const initial = people.find(p => p.id === selectedId) ||
                    people.find(p => p.name === settings.default_walker) || people[0];
    select(initial);
  }

  STRIDE.tap(button, open);
  STRIDE.tap(closeButton, close);
  panel.addEventListener('keydown', event => {
    if (event.key === 'Escape') close();
  });
})();
