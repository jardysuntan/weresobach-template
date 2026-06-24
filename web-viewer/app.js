// WereSoBach viewer — static SPA. No build step.
// Routes:
//   /          → landing (code entry)
//   /t/<code>  → trip view (Crew / Golf / Olympics)
//
// Data:
//   POST /rest/v1/rpc/get_trip_by_join_code  { p_join_code }
//   POST /rest/v1/rpc/get_trip_config        { p_trip_id }
// Realtime is added later via @supabase/supabase-js once we know the trip id.

const SUPABASE_URL = "https://YOUR_PROJECT.supabase.co";
const SUPABASE_ANON_KEY = "YOUR_SUPABASE_ANON_KEY";

// ── RPC helpers ───────────────────────────────────────────
async function rpc(name, body) {
  const r = await fetch(`${SUPABASE_URL}/rest/v1/rpc/${name}`, {
    method: "POST",
    headers: {
      "apikey": SUPABASE_ANON_KEY,
      "Authorization": `Bearer ${SUPABASE_ANON_KEY}`,
      "Content-Type": "application/json",
      "Cache-Control": "no-cache",
    },
    body: JSON.stringify(body),
  });
  if (!r.ok) throw new Error(`${name} → HTTP ${r.status}`);
  return r.json();
}

const lookupTrip  = (code)   => rpc("get_trip_by_join_code", { p_join_code: code });
const loadConfig  = (tripId) => rpc("get_trip_config",       { p_trip_id: tripId });

// ── DOM helpers ──────────────────────────────────────────
const app = document.getElementById("app");

function el(tag, attrs = {}, ...kids) {
  const n = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === "class") n.className = v;
    else if (k.startsWith("on") && typeof v === "function") n.addEventListener(k.slice(2), v);
    else if (v != null) n.setAttribute(k, v);
  }
  for (const kid of kids.flat()) {
    if (kid == null) continue;
    n.appendChild(kid instanceof Node ? kid : document.createTextNode(String(kid)));
  }
  return n;
}

// ── State ────────────────────────────────────────────────
const state = {
  trip: null,        // TripSummary from get_trip_by_join_code
  config: null,      // get_trip_config payload
  activeTab: "crew", // crew | golf | olympics
  realtime: null,    // unsubscribe fn
};

// ── Routing ──────────────────────────────────────────────
function currentRoute() {
  const m = location.pathname.match(/^\/t\/([^/]+)/);
  return m ? { route: "trip", code: decodeURIComponent(m[1]).toUpperCase() } : { route: "landing" };
}

window.addEventListener("popstate", render);

async function render() {
  const r = currentRoute();
  if (r.route === "landing") {
    teardownRealtime();
    renderLanding();
  } else {
    await renderTrip(r.code);
  }
}

// ── Landing ──────────────────────────────────────────────
function renderLanding(initialError) {
  app.innerHTML = "";
  const wrap = el("div", { class: "landing" });
  wrap.appendChild(el("h1", {}, "WereSoBach Viewer"));
  wrap.appendChild(el("p", {}, "Enter a viewer code to follow along — golf, Olympics, crew."));
  const form = el("form");
  const input = el("input", {
    type: "text",
    placeholder: "VIEWER CODE",
    autocomplete: "off",
    autocapitalize: "characters",
    spellcheck: "false",
    required: "required",
    minlength: "4",
  });
  const btn = el("button", { type: "submit" }, "Watch");
  form.appendChild(input);
  form.appendChild(btn);
  const err = el("div", { class: "err" }, initialError || "");
  err.style.display = initialError ? "" : "none";

  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    const code = input.value.trim().toUpperCase();
    if (!code) return;
    btn.disabled = true; err.style.display = "none";
    try {
      const trip = await lookupTrip(code);
      if (!trip) throw new Error("No trip found with that code.");
      // Push state and render trip view.
      history.pushState(null, "", `/t/${encodeURIComponent(code)}`);
      await renderTrip(code, { tripPrefetched: trip });
    } catch (e2) {
      err.textContent = e2.message || "Lookup failed.";
      err.style.display = "";
      btn.disabled = false;
    }
  });

  wrap.appendChild(form);
  wrap.appendChild(err);
  app.appendChild(wrap);
  setTimeout(() => input.focus(), 50);
}

// ── Trip view ────────────────────────────────────────────
async function renderTrip(code, opts = {}) {
  app.innerHTML = `<p class="boot">Loading…</p>`;
  try {
    const trip = opts.tripPrefetched || await lookupTrip(code);
    if (!trip) {
      renderLanding(`No trip found with code "${code}".`);
      history.replaceState(null, "", "/");
      return;
    }
    state.trip = trip;
    state.config = await loadConfig(trip.id);
    paintTrip();
    setupRealtime(trip.id);
  } catch (e) {
    app.innerHTML = "";
    app.appendChild(el("div", { class: "landing" },
      el("h1", {}, "Couldn't load trip"),
      el("p", {}, e.message || "Try again in a moment."),
      el("a", { href: "/", class: "viewer-badge" }, "Back to start"),
    ));
  }
}

function paintTrip() {
  const { trip, config } = state;
  const meta = config?.tripMeta ?? {};
  app.innerHTML = "";

  // Header
  const hdr = el("header", { class: "trip-header" });
  hdr.appendChild(el("h1", {}, meta.name || trip.name || "Trip"));
  const dates = (meta.startDate && meta.endDate)
    ? `${formatDate(meta.startDate)} → ${formatDate(meta.endDate)}`
    : "";
  const loc = meta.location || "";
  const metaLine = [dates, loc].filter(Boolean).join(" · ");
  if (metaLine) hdr.appendChild(el("div", { class: "meta" }, metaLine));
  if (meta.tagline) hdr.appendChild(el("div", { class: "tagline" }, meta.tagline));
  app.appendChild(hdr);

  // Tabs — "drinks" only shows up when the host opted into the counter.
  // Renamed in migration 018 (drink_counts → points_counts table).
  const drinkCounterEnabled = config.tripMeta?.pointsCounterEnabled !== false;
  const visibleTabs = ["crew", "golf", "olympics"];
  if (drinkCounterEnabled) visibleTabs.push("drinks");
  const tabs = el("nav", { class: "tabs" });
  for (const t of visibleTabs) {
    const btn = el("button", {
      class: state.activeTab === t ? "active" : "",
      onclick: () => { state.activeTab = t; paintTrip(); },
    }, t.charAt(0).toUpperCase() + t.slice(1));
    tabs.appendChild(btn);
  }
  app.appendChild(tabs);

  const body = el("section");
  if (state.activeTab === "crew")     body.appendChild(renderCrew(config));
  if (state.activeTab === "golf")     body.appendChild(renderGolf(config));
  if (state.activeTab === "olympics") body.appendChild(renderOlympics(config));
  if (state.activeTab === "drinks")   body.appendChild(renderDrinks(config));
  app.appendChild(body);

  app.appendChild(el("div", { class: "viewer-badge" }, "Viewer · read-only"));
}

// ── Crew ─────────────────────────────────────────────────
function renderCrew(config) {
  const guests = (config.guests || []).slice().sort((a, b) => a.name.localeCompare(b.name));
  if (!guests.length) return el("div", { class: "empty" }, "No crew yet.");

  const grid = el("div", { class: "crew-grid" });
  for (const g of guests) {
    const card = el("div", { class: "crew-card" });
    card.appendChild(el("div", { class: "name" }, g.name));
    if (g.instagram) {
      card.appendChild(el("a", {
        class: "ig", href: `https://instagram.com/${g.instagram}`, target: "_blank", rel: "noopener noreferrer",
      }, "@" + g.instagram));
    }
    const arrival = formatArrival(g.arrivalDate, g.departureDate);
    if (arrival) card.appendChild(el("div", { class: "when" }, arrival));

    const tags = [];
    if (g.isGolfer)  tags.push("Golf");
    if (g.isDayclub) tags.push("Dayclub");
    if (g.isDinner)  tags.push("Dinner");
    if (g.isClub)    tags.push("Club");
    if (tags.length) {
      const wrap = el("div", { class: "tags" });
      for (const t of tags) wrap.appendChild(el("span", { class: "tag" }, t));
      card.appendChild(wrap);
    }
    grid.appendChild(card);
  }
  return grid;
}

// ── Olympics ─────────────────────────────────────────────
function renderOlympics(config) {
  const results = config.contestResults || [];
  const contests = config.contests || [];
  const guests = config.guests || [];
  const guestName = (id) => guests.find((g) => g.id === id)?.name || id;

  // When the creator has flipped the "hide from guests" toggle, viewers
  // get the same suspense banner that anon guests see in the Compose app.
  // No leaderboard, no contest list — just the teaser.
  if (config.tripMeta?.olympicsHiddenForGuests) {
    return renderHiddenOlympicsTeaser(
      contests.length,
      config.tripMeta?.olympicsRevealDate || "",
    );
  }

  if (!contests.length && !results.length) {
    return el("div", { class: "empty" }, "No contests yet.");
  }

  // Total points per player from contest_results.
  const totals = new Map();
  for (const r of results) {
    totals.set(r.playerId, (totals.get(r.playerId) || 0) + (r.points || 0));
  }
  // Also fold in legacy contests.points (jsonb map of playerId → pts)
  // for contests that haven't been re-scored with contest_results yet.
  for (const c of contests) {
    if (!c.points) continue;
    const pts = typeof c.points === "string" ? safeJSON(c.points) : c.points;
    if (!pts) continue;
    for (const [pid, p] of Object.entries(pts)) {
      // Skip if contest_results already covers this player on this contest.
      if (results.some((r) => r.contestId === c.id && r.playerId === pid)) continue;
      totals.set(pid, (totals.get(pid) || 0) + Number(p || 0));
    }
  }

  const wrap = document.createDocumentFragment();

  // Leaderboard
  const board = el("div", { class: "leaderboard" });
  const tbl = el("table");
  const thead = el("thead");
  thead.appendChild(el("tr", {},
    el("th", {}, "#"), el("th", {}, "Player"), el("th", { class: "pts" }, "Points")));
  tbl.appendChild(thead);
  const tbody = el("tbody");
  const ranked = [...totals.entries()].sort((a, b) => b[1] - a[1]);
  if (!ranked.length) {
    tbody.appendChild(el("tr", {}, el("td", { colspan: "3" }, el("div", { class: "empty" }, "No points scored yet."))));
  }
  ranked.forEach(([pid, pts], i) => {
    tbody.appendChild(el("tr", {},
      el("td", { class: "rank" }, String(i + 1)),
      el("td", {}, guestName(pid)),
      el("td", { class: "pts" }, String(pts)),
    ));
  });
  tbl.appendChild(tbody);
  board.appendChild(tbl);
  wrap.appendChild(board);

  // Contest-by-contest results
  const completed = contests.filter((c) => c.status === "completed");
  const active    = contests.filter((c) => c.status === "active");
  const ordered   = [...active, ...completed];

  if (ordered.length) {
    const breakdown = el("div", { class: "contest-results" });
    breakdown.appendChild(el("h2", {}, "Contests"));
    for (const c of ordered) {
      const card = el("div", { class: "card" });
      const head = el("h2", {}, c.title);
      card.appendChild(head);
      if (c.description) card.appendChild(el("div", { class: "sub" }, c.description));
      card.appendChild(el("div", { class: "sub" },
        c.status === "completed" ? "Completed" : "Active"));

      const myResults = results
        .filter((r) => r.contestId === c.id)
        .sort((a, b) => (a.place || 99) - (b.place || 99));
      if (myResults.length) {
        for (const r of myResults) {
          const row = el("div", { class: "row" });
          row.appendChild(el("span", {},
            el("span", { class: "place" }, r.place < 0 ? "🟥" : `#${r.place}`),
            guestName(r.playerId),
          ));
          row.appendChild(el("span", {}, `${r.points >= 0 ? "+" : ""}${r.points} pts`));
          card.appendChild(row);
        }
      } else if (c.points && Object.keys(typeof c.points === "string" ? safeJSON(c.points) || {} : c.points).length) {
        // Legacy free-points map fallback
        const pts = typeof c.points === "string" ? safeJSON(c.points) : c.points;
        for (const [pid, p] of Object.entries(pts)) {
          const row = el("div", { class: "row" });
          row.appendChild(el("span", {}, guestName(pid)));
          row.appendChild(el("span", {}, `${p >= 0 ? "+" : ""}${p} pts`));
          card.appendChild(row);
        }
      } else {
        card.appendChild(el("div", { class: "sub" }, "No results yet."));
      }
      breakdown.appendChild(card);
    }
    wrap.appendChild(breakdown);
  }

  return wrap;
}

// ── Golf ─────────────────────────────────────────────────
function renderGolf(config) {
  const rounds = (config.golfRounds || []).slice().sort((a, b) => (a.date || "").localeCompare(b.date || ""));
  if (!rounds.length) return el("div", { class: "empty" }, "No golf rounds scheduled.");

  const venues = config.venues || [];
  const tees   = config.golfTees || [];
  const scores = config.golfScores || [];
  const guests = config.guests || [];

  const frag = document.createDocumentFragment();
  for (const round of rounds) {
    const venue = venues.find((v) => v.id === round.venueId);
    const venueTees = tees.filter((t) => t.venueId === round.venueId);
    const players = (round.playerIds || [])
      .map((pid) => guests.find((g) => g.id === pid))
      .filter(Boolean);

    const card = el("div", { class: "card" });
    card.appendChild(el("h2", {}, venue?.name || "Round"));
    // gameMode is the source of truth — the legacy free-text `format` lingers
    // for old rounds but the admin UI writes only gameMode now. Prefer it; only
    // fall back to format when gameMode is missing or default.
    const modeLabel = labelForGameMode(round.gameMode);
    const formatPart = modeLabel || round.format;
    const sub = [round.date && formatDate(round.date), formatPart].filter(Boolean).join(" · ");
    if (sub) card.appendChild(el("div", { class: "sub" }, sub));

    if (!players.length) {
      card.appendChild(el("div", { class: "empty" }, "No players assigned."));
      frag.appendChild(card);
      continue;
    }

    // Pick a primary tee for par/SI display (first available; fall back to per-player tee).
    const primaryTee = venueTees[0] || null;

    const wrap = el("div", { class: "scorecard-wrapper" });
    const tbl  = el("table", { class: "scorecard" });

    // Header rows: Hole | 1..18 | Out | In | Total
    const trHole = el("tr", { class: "header-row" });
    trHole.appendChild(el("th", { class: "player" }, "Hole"));
    for (let h = 1; h <= 9; h++)  trHole.appendChild(el("th", {}, String(h)));
    trHole.appendChild(el("th", {}, "OUT"));
    for (let h = 10; h <= 18; h++) trHole.appendChild(el("th", {}, String(h)));
    trHole.appendChild(el("th", {}, "IN"));
    trHole.appendChild(el("th", {}, "TOT"));
    tbl.appendChild(trHole);

    // Par row
    const trPar = el("tr");
    trPar.appendChild(el("td", { class: "player par-row" }, "Par"));
    let outPar = 0, inPar = 0;
    for (let h = 1; h <= 9; h++) {
      const p = parForHole(primaryTee, h);
      outPar += p || 0;
      trPar.appendChild(el("td", { class: "par-row" }, String(p ?? "—")));
    }
    trPar.appendChild(el("td", { class: "par-row total" }, String(outPar || "—")));
    for (let h = 10; h <= 18; h++) {
      const p = parForHole(primaryTee, h);
      inPar += p || 0;
      trPar.appendChild(el("td", { class: "par-row" }, String(p ?? "—")));
    }
    trPar.appendChild(el("td", { class: "par-row total" }, String(inPar || "—")));
    trPar.appendChild(el("td", { class: "par-row total" }, String((outPar + inPar) || "—")));
    tbl.appendChild(trPar);

    // Team-mode rounds (scramble/four-ball/alt-shot/vegas) get one row per
    // team with member names underneath + a "Shots" breadcrumb for scrambles.
    // Score lives on the anchor playerId (the first member of the pairing) —
    // mirrors GolfTeam.forRound + the team-aware scorecard in the app.
    const teams = teamsForRound(round, players);
    const teamMode = teams.length > 0 && isTeamGameMode(round.gameMode);

    if (teamMode) {
      const assignedIds = new Set(teams.flatMap((t) => t.memberIds));
      for (const team of teams) {
        renderTeamRow(tbl, team, round, scores, primaryTee, venueTees, guests);
      }
      // Any roster players not on a team still get their own row so they
      // aren't dropped from the viewer.
      const orphans = players.filter((p) => !assignedIds.has(p.id));
      for (const player of orphans) {
        renderPlayerRow(tbl, player, round, scores, primaryTee, venueTees);
      }
    } else {
      for (const player of players) {
        renderPlayerRow(tbl, player, round, scores, primaryTee, venueTees);
      }
    }

    wrap.appendChild(tbl);
    card.appendChild(wrap);

    // Scramble shot breadcrumbs: render below the table so it doesn't disrupt
    // the column alignment. One line per hole with shots, in player initials.
    if (round.gameMode === "scramble") {
      const shotsNode = renderScrambleShotLog(round, guests);
      if (shotsNode) card.appendChild(shotsNode);
    }

    frag.appendChild(card);
  }
  return frag;
}

function renderPlayerRow(tbl, player, round, scores, primaryTee, venueTees) {
  const tr = el("tr");
  tr.appendChild(el("td", { class: "player" }, player.name));
  let outScore = 0, inScore = 0;
  const playerTeeId = round.playerTees?.[player.id];
  const playerTee = venueTees.find((t) => t.id === playerTeeId) || primaryTee;
  for (let h = 1; h <= 9; h++)  outScore += addScoreCell(tr, scores, round.id, player.id, h, playerTee);
  tr.appendChild(el("td", { class: "total" }, outScore || "—"));
  for (let h = 10; h <= 18; h++) inScore  += addScoreCell(tr, scores, round.id, player.id, h, playerTee);
  tr.appendChild(el("td", { class: "total" }, inScore || "—"));
  tr.appendChild(el("td", { class: "total" }, (outScore + inScore) || "—"));
  tbl.appendChild(tr);
}

function renderTeamRow(tbl, team, round, scores, primaryTee, venueTees, guests) {
  // Team-name row with the anchor's scores. Bold + colored if the host set
  // a color sidecar; the member-list row underneath uses muted text.
  const trTeam = el("tr", { class: "team-row" });
  const nameCell = el("td", { class: "player team-name" }, team.name);
  if (team.colorHex) {
    nameCell.style.borderLeft = `4px solid ${team.colorHex}`;
    nameCell.style.paddingLeft = "8px";
  }
  trTeam.appendChild(nameCell);
  let outScore = 0, inScore = 0;
  const anchorTeeId = round.playerTees?.[team.anchorId];
  const anchorTee = venueTees.find((t) => t.id === anchorTeeId) || primaryTee;
  for (let h = 1; h <= 9; h++)  outScore += addScoreCell(trTeam, scores, round.id, team.anchorId, h, anchorTee);
  trTeam.appendChild(el("td", { class: "total" }, outScore || "—"));
  for (let h = 10; h <= 18; h++) inScore  += addScoreCell(trTeam, scores, round.id, team.anchorId, h, anchorTee);
  trTeam.appendChild(el("td", { class: "total" }, inScore || "—"));
  trTeam.appendChild(el("td", { class: "total" }, (outScore + inScore) || "—"));
  tbl.appendChild(trTeam);

  // Member list row — spans all score columns. No per-member scores in team
  // mode (they share the team score).
  const trMembers = el("tr", { class: "team-members" });
  const names = team.memberIds
    .map((id) => guests.find((g) => g.id === id)?.name)
    .filter(Boolean)
    .join(", ");
  // colSpan = 1 player col + 18 holes + OUT + IN + TOT = 22
  trMembers.appendChild(el("td", { class: "player member-list", colSpan: 22 }, names));
  tbl.appendChild(trMembers);
}

function renderScrambleShotLog(round, guests) {
  const shotsByHole = round.scrambleShots || {};
  const used = Object.keys(shotsByHole).filter((k) => (shotsByHole[k] || []).length);
  if (!used.length) return null;
  const wrap = el("div", { class: "scramble-shots" });
  wrap.appendChild(el("div", { class: "scramble-shots-title" }, "Shots used"));
  const list = el("div", { class: "scramble-shots-list" });
  // Sort by hole number, render as "H3: AB (drive), CD (putt)"
  used
    .map((k) => parseInt(k, 10))
    .filter((n) => !isNaN(n))
    .sort((a, b) => a - b)
    .forEach((hole) => {
      const shots = shotsByHole[String(hole)] || [];
      const summary = shots
        .map((s) => {
          const g = guests.find((x) => x.id === s.playerId);
          const initials = (g?.name || "?")
            .split(/\s+/)
            .map((p) => p[0] || "")
            .join("")
            .slice(0, 2)
            .toUpperCase();
          return s.label ? `${initials} (${s.label})` : initials;
        })
        .join(" → ");
      list.appendChild(el("div", { class: "scramble-shot-row" }, `H${hole}: ${summary}`));
    });
  wrap.appendChild(list);
  return wrap;
}

// ── Drinks (per-day leaderboard, migration 014; renamed migration 018) ──
//
// Counts in points_counts are already weighted by the column's increment
// (a shot tap with increment=0.5 adds 0.5 to count). So the per-cell
// total IS the point value — no further multiplication. Columns come
// from the trip's pointsColumns config; falls back to the wholesome
// defaults if the host hasn't customized.
const FALLBACK_DRINK_COLUMNS = [
  { key: "beer",     label: "Beer",     increment: 1 },
  { key: "shot",     label: "Shot",     increment: 0.5 },
  { key: "cocktail", label: "Cocktail", increment: 1 },
  { key: "soju",     label: "Soju",     increment: 0.5 },
  { key: "wine",     label: "Wine",     increment: 1 },
];

function drinkColumns(config) {
  const cols = config.tripMeta?.pointsColumns;
  if (Array.isArray(cols) && cols.length > 0) return cols;
  return FALLBACK_DRINK_COLUMNS;
}

/**
 * "4 beers · 12 shots · 5 sojus · 1 cocktail" — small subline under
 * each leaderboard row. Computes tap count from weighted count by
 * dividing by the column's increment, so half-point columns (shots,
 * soju) read as the actual physical drink count rather than the
 * weighted score.
 */
function formatDrinkBreakdown(counts, columns, playerId, day) {
  const parts = [];
  for (const col of columns) {
    const raw = sumDrinkRows(counts, playerId, col.key, day);
    if (raw <= 0) continue;
    const inc = Number(col.increment) || 1;
    const taps = Math.round(raw / inc);
    if (taps <= 0) continue;
    const noun = (col.label || col.key).toLowerCase();
    parts.push(`${taps} ${taps === 1 ? noun : noun + "s"}`);
  }
  return parts.join(" · ");
}

function renderDrinks(config) {
  const guests = config.guests || [];
  const counts = config.pointsCounts || [];
  const columns = drinkColumns(config);
  const days = enumerateTripDaysJs(
    config.tripMeta?.startDate, config.tripMeta?.endDate,
  );
  if (state.selectedDrinkDay === undefined) {
    state.selectedDrinkDay = defaultSelectedDayJs(days);
  }
  const wrap = el("div", { class: "drinks-wrap" });

  // Day chip selector
  if (days.length > 0) {
    const chips = el("div", { class: "day-chips" });
    chips.appendChild(makeDayChip("All days", state.selectedDrinkDay === null, () => {
      state.selectedDrinkDay = null;
      paintTrip();
    }));
    days.forEach((d, idx) => {
      chips.appendChild(makeDayChip(
        `Day ${idx + 1} · ${formatDate(d)}`,
        state.selectedDrinkDay === d,
        () => { state.selectedDrinkDay = d; paintTrip(); },
      ));
    });
    wrap.appendChild(chips);
  }

  // Leaderboard
  const selected = state.selectedDrinkDay;
  const board = guests.map((g) => {
    // Counts are already weighted by per-column increment, so just sum
    // them straight. No DRINK_WEIGHTS multiplier (that was the legacy
    // pre-migration-018 behavior and was double-counting weights).
    const total = columns.reduce((acc, col) => {
      return acc + sumDrinkRows(counts, g.id, col.key, selected);
    }, 0);
    return { guest: g, total };
  }).filter((r) => r.total > 0)
    .sort((a, b) => b.total - a.total);

  const card = el("div", { class: "card" });
  card.appendChild(el("h2", {}, selected == null
    ? "Drink Leaderboard · All days"
    : `Drink Leaderboard · ${formatDate(selected)}`));
  if (board.length === 0) {
    card.appendChild(el("div", { class: "empty" },
      selected == null ? "No drinks recorded yet."
                       : "No drinks recorded for this day."));
  } else {
    const list = el("div", { class: "drink-board" });
    board.forEach((row, idx) => {
      const line = el("div", { class: "drink-board-row" });
      line.appendChild(el("span", { class: "rank" }, `#${idx + 1}`));
      // Name cell stacks the name and the small per-drink breakdown so
      // the grid stays a single row at the top level. Breakdown skipped
      // when empty (shouldn't happen since total > 0, but defensive).
      const nameCell = el("div", { class: "name-cell" });
      nameCell.appendChild(el("span", { class: "name" }, row.guest.name));
      const breakdown = formatDrinkBreakdown(counts, columns, row.guest.id, selected);
      if (breakdown) {
        nameCell.appendChild(el("span", { class: "breakdown" }, breakdown));
      }
      line.appendChild(nameCell);
      line.appendChild(el("span", { class: "score" }, formatDrinkTotal(row.total)));
      list.appendChild(line);
    });
    card.appendChild(list);
  }
  wrap.appendChild(card);
  return wrap;
}

function sumDrinkRows(counts, playerId, columnKey, day) {
  let total = 0;
  for (const dc of counts) {
    // Migration 018 renamed the discriminator column from drinkType →
    // columnKey. Keep the drinkType fallback so old cached configs (if
    // any in someone's browser localStorage) still render.
    const key = dc.columnKey ?? dc.drinkType;
    if (dc.playerId !== playerId || key !== columnKey) continue;
    if (day != null && dc.dayDate !== day) continue;
    total += Number(dc.count) || 0;
  }
  return total;
}

function makeDayChip(label, selected, onClick) {
  return el("button", {
    class: "day-chip" + (selected ? " selected" : ""),
    onclick: onClick,
  }, label);
}

function enumerateTripDaysJs(startIso, endIso) {
  if (!startIso || !endIso) return [];
  const m = /^(\d{4})-(\d{2})-(\d{2})$/;
  const s = m.exec(startIso); const e = m.exec(endIso);
  if (!s || !e) return [];
  const start = new Date(Number(s[1]), Number(s[2]) - 1, Number(s[3]));
  const end   = new Date(Number(e[1]), Number(e[2]) - 1, Number(e[3]));
  if (end < start) return [];
  const out = [];
  const cur = new Date(start);
  for (let i = 0; i < 365 && cur <= end; i++) {
    out.push(isoFromDate(cur));
    cur.setDate(cur.getDate() + 1);
  }
  return out;
}

function defaultSelectedDayJs(days) {
  if (!days.length) return null;
  const today = isoFromDate(new Date());
  if (today < days[0]) return days[0];
  if (today > days[days.length - 1]) return days[days.length - 1];
  return today;
}

function isoFromDate(d) {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

function formatDrinkTotal(total) {
  // 0.5-step display — match the app's drinkWeightedTotalDisplay.
  if (Number.isInteger(total)) return String(total);
  return total.toFixed(1).replace(/\.0$/, "");
}

function teamsForRound(round, players) {
  const pairings = round.pairings || [];
  if (!pairings.length) return [];
  return pairings
    .map((memberIds, idx) => ({
      index: idx,
      memberIds: memberIds || [],
      anchorId: (memberIds || [])[0] || "",
      name: round.gameConfig?.[`team_${idx}_name`] || `Team ${idx + 1}`,
      colorHex: round.gameConfig?.[`team_${idx}_color`] || null,
    }))
    .filter((t) => t.memberIds.length > 0);
}

function isTeamGameMode(mode) {
  return mode === "scramble" || mode === "four_ball" ||
         mode === "alternate_shot" || mode === "vegas";
}

function addScoreCell(tr, scores, roundId, playerId, hole, tee) {
  const s = scores.find((x) => x.roundId === roundId && x.playerId === playerId && x.hole === hole);
  const score = s?.score;
  const par   = parForHole(tee, hole) ?? s?.par ?? null;
  const cls = score == null ? "" : scoreClass(score, par);
  tr.appendChild(el("td", { class: cls }, score != null ? String(score) : "—"));
  return score || 0;
}

function parForHole(tee, hole) {
  if (!tee) return null;
  // GolfTee has `holes` (JSON array of {hole, par, si}) or flat fields.
  const arr = tee.holes || tee.holeData;
  if (Array.isArray(arr)) {
    const found = arr.find((h) => h.hole === hole || h.number === hole);
    return found?.par ?? null;
  }
  return tee[`par${hole}`] ?? null;
}

function scoreClass(score, par) {
  if (par == null || score == null) return "";
  const diff = score - par;
  if (diff <= -2) return "s-eagle";
  if (diff === -1) return "s-birdie";
  if (diff === 0)  return "s-par";
  if (diff === 1)  return "s-bogey";
  return "s-dbogey";
}

// ── Realtime ─────────────────────────────────────────────
async function setupRealtime(tripId) {
  teardownRealtime();
  // Lazy-load the supabase client for realtime; static imports keep the
  // landing page light.
  let createClient;
  try {
    ({ createClient } = await import("https://esm.sh/@supabase/supabase-js@2.45.4?bundle"));
  } catch {
    return; // realtime is best-effort
  }
  const sb = createClient(SUPABASE_URL, SUPABASE_ANON_KEY, {
    realtime: { params: { eventsPerSecond: 5 } },
  });
  const refresh = debounce(async () => {
    try {
      state.config = await loadConfig(tripId);
      paintTrip();
    } catch {}
  }, 600);

  const ch = sb.channel(`viewer-${tripId}`)
    .on("postgres_changes", { event: "*", schema: "public", table: "golf_scores",     filter: `tripId=eq.${tripId}` }, refresh)
    .on("postgres_changes", { event: "*", schema: "public", table: "contest_results", filter: `tripId=eq.${tripId}` }, refresh)
    .on("postgres_changes", { event: "*", schema: "public", table: "contests",        filter: `tripId=eq.${tripId}` }, refresh)
    .on("postgres_changes", { event: "*", schema: "public", table: "guests",          filter: `tripId=eq.${tripId}` }, refresh)
    .on("postgres_changes", { event: "*", schema: "public", table: "points_counts",   filter: `tripId=eq.${tripId}` }, refresh)
    // trips itself — needed so toggles like olympicsHiddenForGuests, and
    // tripMeta edits (name, dates, reveal date) repaint without a manual
    // reload. Filtered on id, not tripId, because trips IS the trip.
    .on("postgres_changes", { event: "*", schema: "public", table: "trips",           filter: `id=eq.${tripId}` },      refresh)
    .subscribe();

  state.realtime = () => { sb.removeChannel(ch); };
}

function teardownRealtime() {
  try { state.realtime?.(); } catch {}
  state.realtime = null;
}

function debounce(fn, ms) {
  let t = null;
  return (...args) => { clearTimeout(t); t = setTimeout(() => fn(...args), ms); };
}

// ── utils ────────────────────────────────────────────────
function formatDate(iso) {
  if (!iso) return "";
  // iso is "YYYY-MM-DD"
  const [y, m, d] = iso.split("-").map(Number);
  if (!y) return iso;
  return new Date(y, (m || 1) - 1, d || 1)
    .toLocaleDateString(undefined, { month: "short", day: "numeric" });
}

/** "2026-05-29" → "Friday May 29". Empty/invalid → "". */
function formatDateLong(iso) {
  if (!iso || iso.length !== 10) return "";
  const [y, m, d] = iso.split("-").map(Number);
  if (!y || !m || !d) return "";
  return new Date(y, m - 1, d).toLocaleDateString(undefined, {
    weekday: "long", month: "long", day: "numeric",
  });
}

/** Suspense banner shown to viewers/guests when the creator has hidden
 *  the Olympics list. Mirrors the Compose app's HiddenOlympicsTeaser. */
function renderHiddenOlympicsTeaser(gameCount, revealDateIso) {
  const card = el("div", { class: "olympics-teaser" });
  const trophy = el("div", { class: "trophy" });
  trophy.innerHTML =
    '<svg viewBox="0 0 24 24"><path d="M7 4V2h10v2h4v2c0 2.2-1.8 4-4 4h-.3a5 5 0 0 1-3.7 3.9V17h3v2H8v-2h3v-3.1A5 5 0 0 1 7.3 10H7c-2.2 0-4-1.8-4-4V4h4Zm0 2H5c0 1.1.9 2 2 2V6Zm10 2c1.1 0 2-.9 2-2h-2v2Z"/></svg>';
  card.appendChild(trophy);

  const word = gameCount === 1 ? "Game" : "Games";
  card.appendChild(el("div", { class: "title" }, `${gameCount} ${word} Hidden`));

  const dateLabel = formatDateLong(revealDateIso);
  const subtitle = dateLabel
    ? `Hidden until ${dateLabel} — get ready`
    : "Hidden until reveal — get ready";
  card.appendChild(el("div", { class: "subtitle" }, subtitle));
  return card;
}
function formatArrival(arrival, departure) {
  if (!arrival && !departure) return "";
  if (arrival && departure) return `${formatDate(arrival)} → ${formatDate(departure)}`;
  return formatDate(arrival || departure);
}
function safeJSON(s) {
  try { return JSON.parse(s); } catch { return null; }
}

// Mirror of GolfGameMode.label in the KMP app. Keep in sync with
// composeApp/.../model/GolfGameMode.kt — admins set this in the app and the
// viewer should show the same label they picked.
const GOLF_GAME_MODE_LABELS = {
  stroke_play:    "Stroke play",
  scramble:       "Scramble",
  match_play:     "Match play",
  four_ball:      "Four-ball",
  alternate_shot: "Alternate shot",
  vegas:          "Vegas",
};
function labelForGameMode(mode) {
  if (!mode) return "";
  return GOLF_GAME_MODE_LABELS[mode] || "";
}

// Boot
render();
