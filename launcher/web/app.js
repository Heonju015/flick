"use strict";

// ------------------------------------------------------------ api
const token = new URLSearchParams(location.search).get("t") || sessionStorage.getItem("t") || "";
sessionStorage.setItem("t", token);
history.replaceState(null, "", "/");

async function api(path, body, timeoutMs = 20000) {
  // A request that never answers must not freeze the page (polling waits on these).
  const ctl = new AbortController();
  const timer = setTimeout(() => ctl.abort(), timeoutMs);
  const opts = { headers: { "X-Bambam-Token": token }, signal: ctl.signal };
  if (body !== undefined) {
    opts.method = "POST";
    opts.headers["Content-Type"] = "application/json";
    opts.body = JSON.stringify(body);
  }
  try {
    const res = await fetch(path, opts);
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.error || res.statusText);
    return data;
  } catch (e) {
    if (e.name === "AbortError") throw new Error("런처가 응답하지 않습니다");
    throw e;
  } finally { clearTimeout(timer); }
}

const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const COLORS = ["#a77bff", "#ff7bc8", "#7bb8ff", "#5fe0b0", "#ffb86b", "#ff6b8b"];
const PLAY_ICON = '<svg viewBox="0 0 24 24"><path d="M7 4.5v15l12-7.5z"/></svg>';

let state = null;
let task = { running: false, seq: -1 };
let current = { page: "home", profile: null, tab: "mod", kind: "mod", target: null };

function toast(msg, err) {
  const t = $("#toast");
  t.textContent = msg;
  t.className = "toast show" + (err ? " err" : "");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => (t.className = "toast" + (err ? " err" : "")), err ? 7000 : 3200);
}

async function guarded(fn) {
  try { return await fn(); } catch (e) { toast(e.message, true); }
}

function compact(n) {
  if (n >= 1e6) return (n / 1e6).toFixed(n >= 1e7 ? 0 : 1) + "M";
  if (n >= 1e3) return (n / 1e3).toFixed(n >= 1e4 ? 0 : 1) + "K";
  return String(n);
}

function ago(iso) {
  if (!iso || iso.startsWith("0001")) return "아직 플레이 안 함";
  const s = (Date.now() - new Date(iso)) / 1000;
  if (s < 60) return "방금 플레이";
  if (s < 3600) return Math.floor(s / 60) + "분 전";
  if (s < 86400) return Math.floor(s / 3600) + "시간 전";
  return Math.floor(s / 86400) + "일 전";
}

const avatarURL = (uuid) => `https://mc-heads.net/avatar/${uuid}/64`;
const profile = (id) => state.profiles.find((p) => p.id === id);
const counts = (p) => ({
  mods: p.content.filter((c) => c.kind === "mod").length + (p.packFiles || []).filter((f) => f.path.startsWith("mods/")).length,
  packs: p.content.filter((c) => c.kind === "resourcepack").length,
});
const gb = (mb) => (mb / 1024).toFixed(mb % 1024 ? 1 : 0) + " GB";

function badge(p) {
  const icon = p.pack && p.pack.iconUrl ? `<img src="${esc(p.pack.iconUrl)}" alt="">` : esc((p.name[0] || "?").toUpperCase());
  return `<div class="badge" style="--c:${esc(p.color)}">${icon}</div>`;
}

// ------------------------------------------------------------ navigation
function go(page, opts = {}) {
  Object.assign(current, opts, { page });
  $$(".page").forEach((el) => el.classList.toggle("on", el.id === "page-" + page));
  const nav = page === "profile" ? "profiles" : page;
  $$(".nav").forEach((b) => b.classList.toggle("on", b.dataset.page === nav));
  closeMenus();
  render();
  if (page === "browse") search(true);
}

$$(".nav").forEach((b) => (b.onclick = () => go(b.dataset.page)));
document.addEventListener("click", (e) => {
  const g = e.target.closest("[data-goto]");
  if (g) go(g.dataset.goto);
  const b = e.target.closest("[data-browse]");
  if (b) openBrowse(b.dataset.browse);
  if (e.target.closest("[data-close]") || e.target.classList.contains("modal")) closeModals();
  if (!e.target.closest(".play-box")) closeMenus();
});
document.addEventListener("keydown", (e) => { if (e.key === "Escape") { closeModals(); closeMenus(); } });

function openBrowse(kind, target) {
  current.kind = kind;
  if (target) current.target = target;
  $$("#kindTabs button").forEach((x) => x.classList.toggle("on", x.dataset.kind === kind));
  go("browse");
}

function closeMenus() { $("#profileMenu").classList.remove("open"); }
function closeModals() { $$(".modal").forEach((m) => m.classList.add("hidden")); }

// ------------------------------------------------------------ state + render
async function refresh() {
  state = await api("/api/state");
  state.accounts = state.accounts || [];
  state.profiles.forEach((p) => { p.content = p.content || []; p.packFiles = p.packFiles || []; });
  if (!current.target || !profile(current.target)) current.target = state.selectedProfile;
  render();
}

function render() {
  if (!state) return;
  $("#ver").textContent = "v" + state.version;
  $("#heroSub").textContent = `Minecraft ${state.minecraft} · Fabric · 클라이언트 v${state.version}`;
  renderAccount();
  renderHome();
  if (current.page === "profiles") renderProfiles();
  if (current.page === "profile") renderDetail();
  if (current.page === "settings") renderSettings();
  if (current.page === "browse") renderTarget();
}

function selectedAccount() { return state.accounts.find((a) => a.key === state.selectedAccount); }

function setAvatar(img, acc) {
  img.onerror = () => { img.onerror = null; img.src = "data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEAAAAALAAAAAABAAEAAAIBTAA7"; };
  if (acc) img.src = avatarURL(acc.uuid); else img.removeAttribute("src");
}

function renderAccount() {
  const acc = selectedAccount();
  $("#accName").textContent = acc ? acc.name : "로그인";
  $("#accSource").textContent = acc ? acc.source : "계정을 추가하세요";
  setAvatar($("#accAvatar"), acc);
}

function renderHome() {
  const p = profile(state.selectedProfile) || state.profiles[0];
  $("#pickName").textContent = p.name;
  $("#pickDot").style.background = p.color;
  $("#pickDot").style.color = p.color;
  $("#profileMenu").innerHTML = state.profiles.map((x) => {
    const c = counts(x);
    return `<button data-id="${esc(x.id)}" class="${x.id === p.id ? "on" : ""}"><span class="dot" style="background:${esc(x.color)};color:${esc(x.color)}"></span>${esc(x.name)}<small>모드 ${c.mods}</small></button>`;
  }).join("") + `<button data-new><span class="dot" style="background:#555"></span>+ 새 모드팩</button>`;

  const recent = state.profiles.slice(0, 3);
  $("#recent").innerHTML = recent.map(profileCard).join("");
  bindCards($("#recent"));
  updatePlayButton();
}

function profileCard(p) {
  const c = counts(p);
  return `<div class="pcard" style="--c:${esc(p.color)}" data-id="${esc(p.id)}" role="button">
    <div class="top">${badge(p)}<div style="min-width:0"><b>${esc(p.name)}</b><small>${ago(p.lastPlayed)}</small></div></div>
    <div class="stats"><span class="chip">모드 ${c.mods}</span><span class="chip">리소스팩 ${c.packs}</span>${p.pack ? '<span class="chip">모드팩</span>' : ""}</div>
    <button class="go" data-play="${esc(p.id)}" title="플레이">${PLAY_ICON}</button></div>`;
}

function bindCards(root) {
  $$(".pcard[data-id]", root).forEach((card) => {
    card.onclick = (e) => {
      const play = e.target.closest("[data-play]");
      if (play) { e.stopPropagation(); launch(play.dataset.play); return; }
      go("profile", { profile: card.dataset.id, tab: "mod" });
    };
  });
}

function renderProfiles() {
  $("#profileGrid").innerHTML = state.profiles.map(profileCard).join("") +
    `<button class="pcard add" id="addCard"><span>+</span>새 모드팩</button>`;
  bindCards($("#profileGrid"));
  $("#addCard").onclick = openNewProfile;
}

$("#profilePick").onclick = (e) => { e.stopPropagation(); $("#profileMenu").classList.toggle("open"); };
$("#profileMenu").onclick = (e) => {
  const b = e.target.closest("button");
  if (!b) return;
  closeMenus();
  if (b.hasAttribute("data-new")) return openNewProfile();
  guarded(async () => { await api("/api/select", { profile: b.dataset.id }); await refresh(); });
};

// ------------------------------------------------------------ profile detail
function renderDetail() {
  const p = profile(current.profile);
  if (!p) return go("profiles");
  const c = counts(p);
  $("#dBadge").outerHTML = badge(p).replace('class="badge"', 'class="badge" id="dBadge"');
  $("#dName").textContent = p.name;
  $("#dMeta").textContent = `모드 ${c.mods} · 리소스팩 ${c.packs} · ${ago(p.lastPlayed)}` + (p.pack ? ` · ${p.pack.title} ${p.pack.version}` : "");
  $$("#dTabs button").forEach((b) => b.classList.toggle("on", b.dataset.tab === current.tab));
  const settings = current.tab === "settings";
  $("#dList").classList.toggle("hidden", settings);
  $("#dSettings").classList.toggle("hidden", !settings);
  if (settings) return renderDetailSettings(p);

  const kind = current.tab;
  const items = p.content.filter((x) => x.kind === kind);
  const label = kind === "mod" ? "모드" : "리소스팩";
  let html = `<div class="row-head" style="margin:0 0 4px"><span style="color:var(--sub);font-size:13px">${items.length}개</span>
    <button class="btn primary" id="addContent">+ ${label} 추가</button></div>`;
  if (kind === "mod" && p.packFiles && p.packFiles.length) {
    html += `<div class="item"><div class="ph"></div><div class="meta"><b>${esc(p.pack ? p.pack.title : "모드팩")} 기본 파일</b><small>${p.packFiles.length}개 · 모드팩에 포함</small></div></div>`;
  }
  html += items.map((x) => `<div class="item ${x.enabled ? "" : "off"}">
      ${x.iconUrl ? `<img src="${esc(x.iconUrl)}" alt="">` : '<div class="ph"></div>'}
      <div class="meta"><b>${esc(x.title)}</b>${x.dependency ? '<span class="tag">필수 의존성</span>' : ""}<small>${esc(x.version)} · ${esc(x.filename)}</small></div>
      <button class="switch ${x.enabled ? "on" : ""}" data-toggle="${esc(x.projectId)}" title="켜기/끄기"></button>
      <button class="icon-btn" data-remove="${esc(x.projectId)}" title="삭제"><svg viewBox="0 0 24 24"><path d="M5 7h14M10 11v6M14 11v6M6 7l1 12h10l1-12M9 7V4h6v3"/></svg></button>
    </div>`).join("");
  if (!items.length && !(kind === "mod" && p.packFiles && p.packFiles.length)) {
    html += `<div class="empty"><b>아직 ${label}가 없어요</b>Modrinth에서 ${kind === "mod" ? "Fabric 모드" : "리소스팩"}를 찾아 추가하세요</div>`;
  }
  $("#dList").innerHTML = html;
  $("#addContent").onclick = () => openBrowse(kind, p.id);
  $$("[data-toggle]", $("#dList")).forEach((b) => (b.onclick = () => guarded(async () => {
    await api("/api/content/toggle", { profile: p.id, projectId: b.dataset.toggle, enabled: !b.classList.contains("on") });
    await refresh();
  })));
  $$("[data-remove]", $("#dList")).forEach((b) => (b.onclick = () => guarded(async () => {
    await api("/api/content/remove", { profile: p.id, projectId: b.dataset.remove });
    await refresh();
    toast("삭제했습니다");
  })));
}

$$("#dTabs button").forEach((b) => (b.onclick = () => { current.tab = b.dataset.tab; renderDetail(); }));
$("#dPlay").onclick = () => launch(current.profile);
$("#dFolder").onclick = () => guarded(() => api("/api/profiles/open", { id: current.profile }));

function setRange(input, value) {
  input.value = value;
  input.style.setProperty("--p", ((value - input.min) / (input.max - input.min)) * 100 + "%");
}

function renderDetailSettings(p) {
  if (document.activeElement !== $("#dRename")) $("#dRename").value = p.name;
  colorPicker($("#dColors"), p.color, (c) => updateProfile({ color: c }));
  const mem = $("#dMem");
  mem.max = state.settings.maxMemoryMb;
  setRange(mem, p.memoryMb || 0);
  $("#dMemLabel").textContent = p.memoryMb ? gb(p.memoryMb) : `기본값 (${gb(state.settings.memoryMb)})`;
  $("#dOpt").classList.toggle("on", p.optimization);
  $("#dDelete").closest(".danger").classList.toggle("hidden", p.id === "default");
}

function updateProfile(fields) {
  return guarded(async () => { await api("/api/profiles/update", { id: current.profile, ...fields }); await refresh(); });
}

$("#dRename").onchange = (e) => updateProfile({ name: e.target.value });
$("#dMem").oninput = (e) => {
  const v = +e.target.value;
  setRange(e.target, v);
  $("#dMemLabel").textContent = v ? gb(Math.max(1024, v)) : `기본값 (${gb(state.settings.memoryMb)})`;
};
$("#dMem").onchange = (e) => updateProfile({ memoryMb: +e.target.value });
$("#dOpt").onclick = (e) => updateProfile({ optimization: !e.target.classList.contains("on") });
$("#dDelete").onclick = () => {
  const p = profile(current.profile);
  if (!confirm(`'${p.name}' 모드팩을 삭제할까요? 월드와 설정도 함께 지워집니다.`)) return;
  guarded(async () => { await api("/api/profiles/delete", { id: p.id }); await refresh(); go("profiles"); toast("삭제했습니다"); });
};

function colorPicker(el, value, onPick) {
  el.innerHTML = COLORS.map((c) => `<button type="button" style="--c:${c}" data-c="${c}" class="${c === value ? "on" : ""}"></button>`).join("");
  $$("button", el).forEach((b) => (b.onclick = () => {
    $$("button", el).forEach((x) => x.classList.toggle("on", x === b));
    onPick(b.dataset.c);
  }));
}

// ------------------------------------------------------------ new profile
let newColor = COLORS[0];
function openNewProfile() {
  newColor = COLORS[state.profiles.length % COLORS.length];
  colorPicker($("#newColors"), newColor, (c) => (newColor = c));
  $("#newName").value = "";
  $("#newModal").classList.remove("hidden");
  setTimeout(() => $("#newName").focus(), 30);
}
$("#newProfileBtn").onclick = openNewProfile;
$("#newForm").onsubmit = (e) => {
  e.preventDefault();
  guarded(async () => {
    const p = await api("/api/profiles/create", { name: $("#newName").value, color: newColor });
    closeModals();
    current.target = p.id;
    await refresh();
    go("profile", { profile: p.id, tab: "mod" });
    toast(`'${p.name}' 모드팩을 만들었습니다`);
  });
};

// ------------------------------------------------------------ browse
let searchSeq = 0, offset = 0, total = 0;
const installed = () => {
  const p = profile(current.target);
  return new Set(p ? p.content.map((c) => c.projectId) : []);
};

function renderTarget() {
  const sel = $("#target");
  sel.innerHTML = state.profiles.map((p) => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join("");
  sel.value = current.target;
  $("#targetWrap").classList.toggle("hidden", current.kind === "modpack");
}
$("#target").onchange = (e) => { current.target = e.target.value; markInstalled(); };

$$("#kindTabs button").forEach((b) => (b.onclick = () => {
  current.kind = b.dataset.kind;
  $$("#kindTabs button").forEach((x) => x.classList.toggle("on", x === b));
  renderTarget();
  search(true);
}));
let qTimer;
$("#q").oninput = () => { clearTimeout(qTimer); qTimer = setTimeout(() => search(true), 280); };
$("#sort").onchange = () => search(true);
$("#moreBtn").onclick = () => search(false);

async function search(reset) {
  const seq = ++searchSeq;
  if (reset) {
    offset = 0;
    $("#results").innerHTML = '<div class="skel"></div>'.repeat(6);
    $("#moreBtn").classList.add("hidden");
  }
  try {
    const q = new URLSearchParams({ kind: current.kind, q: $("#q").value, sort: $("#sort").value, offset });
    const res = await api("/api/modrinth/search?" + q);
    if (seq !== searchSeq) return;
    total = res.total;
    const html = res.hits.map(resultCard).join("");
    if (reset) $("#results").innerHTML = html || '<div class="empty" style="grid-column:1/-1"><b>결과가 없어요</b>다른 검색어를 입력해 보세요</div>';
    else $("#results").insertAdjacentHTML("beforeend", html);
    offset += res.hits.length;
    $("#moreBtn").classList.toggle("hidden", offset >= total);
    markInstalled();
  } catch (e) {
    if (seq !== searchSeq) return;
    $("#results").innerHTML = `<div class="empty" style="grid-column:1/-1"><b>불러오지 못했어요</b>${esc(e.message)}</div>`;
  }
}

function resultCard(h) {
  return `<div class="res" data-id="${esc(h.project_id)}" data-title="${esc(h.title)}">
    ${h.icon_url ? `<img src="${esc(h.icon_url)}" alt="" loading="lazy">` : '<div class="ph"></div>'}
    <div class="body"><b>${esc(h.title)}</b><span class="by">by ${esc(h.author)}</span>
      <p>${esc(h.description)}</p>
      <div class="foot"><span>↓ ${compact(h.downloads)}</span><span>♥ ${compact(h.follows)}</span><button class="btn primary" data-install>설치</button></div>
    </div></div>`;
}

function markInstalled() {
  const have = current.kind === "modpack" ? new Set(state.profiles.filter((p) => p.pack).map((p) => p.pack.projectId)) : installed();
  $$(".res").forEach((r) => {
    const b = $("[data-install]", r);
    if (!b || b.dataset.busy) return;
    const done = have.has(r.dataset.id);
    b.textContent = done ? "설치됨" : "설치";
    b.className = "btn " + (done ? "done" : "primary");
    b.disabled = done;
  });
}

$("#results").onclick = (e) => {
  const b = e.target.closest("[data-install]");
  if (!b || b.disabled) return;
  const card = b.closest(".res");
  guarded(async () => {
    await api("/api/content/add", { profile: current.target, projectId: card.dataset.id, kind: current.kind, title: card.dataset.title });
    b.dataset.busy = "1";
    b.disabled = true;
    b.innerHTML = '<span class="spin" style="display:inline-block;vertical-align:-2px"></span>';
    pollTask();
  });
};

// ------------------------------------------------------------ settings
function renderSettings() {
  const s = state.settings;
  const mem = $("#mem");
  mem.max = s.maxMemoryMb;
  if (document.activeElement !== mem) setRange(mem, s.memoryMb);
  $("#memLabel").textContent = gb(+mem.value);
  $("#optSwitch").classList.toggle("on", s.optimization);
  $("#closeSwitch").classList.toggle("on", s.closeOnLaunch);
  $("#homePath").textContent = state.home;
  if (document.activeElement !== $("#clientId")) $("#clientId").value = s.msClientId || "";
  $("#aboutVer").textContent = "v" + state.version;
  $("#aboutMc").textContent = state.minecraft;
  $("#aboutFabric").textContent = state.fabric;
}
const saveSettings = (s) => guarded(async () => { await api("/api/settings", s); await refresh(); });
$("#mem").oninput = (e) => { setRange(e.target, +e.target.value); $("#memLabel").textContent = gb(+e.target.value); };
$("#mem").onchange = (e) => saveSettings({ memoryMb: +e.target.value });
$("#optSwitch").onclick = (e) => saveSettings({ optimization: !e.target.classList.contains("on") });
$("#closeSwitch").onclick = (e) => saveSettings({ closeOnLaunch: !e.target.classList.contains("on") });
$("#clientId").onchange = (e) => guarded(async () => {
  await api("/api/settings", { msClientId: e.target.value.trim() });
  await refresh();
  toast(e.target.value.trim() ? "앱 ID를 저장했습니다. 계정 창에서 바로 로그인할 수 있어요" : "앱 ID를 지웠습니다");
});
$("#report").onclick = () => guarded(async () => {
  const r = await api("/api/report", {});
  try {
    await navigator.clipboard.writeText(r.text);
    toast("문제 보고서를 복사했습니다. 채팅에 붙여넣어 주세요");
  } catch {
    await api("/api/log/open", { report: true });
    toast("보고서를 report.txt로 저장했습니다: " + r.path);
  }
});
$("#openLog").onclick = () => guarded(() => api("/api/log/open", {}));
$("#openHome").onclick = () => guarded(() => api("/api/profiles/open", { id: "" }));

// ------------------------------------------------------------ accounts
$("#accountBtn").onclick = openAccounts;
function openAccounts() {
  renderAccounts();
  $("#accModal").classList.remove("hidden");
}

function renderAccounts() {
  const list = $("#accList");
  list.innerHTML = state.accounts.length ? state.accounts.map((a) => `
    <div class="acc ${a.key === state.selectedAccount ? "on" : ""}" data-key="${esc(a.key)}" role="button">
      <img class="avatar" data-uuid="${esc(a.uuid)}" alt="">
      <div class="acc-text"><b>${esc(a.name)}</b><small>${esc(a.source)}</small></div>
      ${a.kind !== "imported" ? `<button class="x" data-del="${esc(a.key)}" title="로그아웃"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg></button>` : ""}
    </div>`).join("") : '<p class="note" style="margin:0 0 4px">로그인된 계정이 없습니다.</p>';
  $$("img[data-uuid]", list).forEach((img) => setAvatar(img, { uuid: img.dataset.uuid }));
  $$(".acc", list).forEach((el) => (el.onclick = (e) => {
    const del = e.target.closest("[data-del]");
    guarded(async () => {
      if (del) await api("/api/accounts/remove", { key: del.dataset.del });
      else await api("/api/select", { account: el.dataset.key });
      await refresh();
      renderAccounts();
    });
  }));
}

// Microsoft sign-in. With an app ID: Microsoft's own sign-in page in a popup. Without one: the official
// Minecraft launcher opens, the player signs in there, and the account shows up here by itself.
let msTimer = null;
function stopWaiting() {
  clearInterval(msTimer);
  msTimer = null;
  $("#msWait").classList.add("hidden");
  $("#msLogin").disabled = false;
}

function waitForAccount(isDone, timeoutMs) {
  const known = new Set(state.accounts.map((a) => a.key));
  const until = Date.now() + timeoutMs;
  clearInterval(msTimer);
  msTimer = setInterval(async () => {
    await refresh().catch(() => {});
    const fresh = state.accounts.find((a) => !known.has(a.key) && a.kind !== "offline");
    if (fresh) {
      stopWaiting();
      await api("/api/select", { account: fresh.key }).catch(() => {});
      await refresh().catch(() => {});
      renderAccounts();
      toast(`${fresh.name} 계정으로 로그인했습니다`);
    } else if (isDone() || Date.now() > until) {
      stopWaiting();
    } else if (!state.settings.msReady && Date.now() > until - 15 * 60e3 + 120e3) {
      // Some launcher versions keep their session where other programs cannot read it.
      $("#msWaitText").textContent = "로그인했는데 연결되지 않으면, 공식 런처를 완전히 껐다 켜 보세요. 그래도 안 되면 Prism Launcher에 로그인하면 확실히 연결됩니다.";
    }
  }, 1500);
}

// The Microsoft sign-in window. Opened synchronously inside the click so the popup is never blocked;
// `prepare` may run first (e.g. saving the app ID) while the window shows a blank page.
async function openMsWindow(prepare) {
  const w = window.open("about:blank", "mslogin", "width=520,height=680");
  if (!w) throw new Error("로그인 창을 열 수 없습니다 (팝업 차단)");
  try {
    if (prepare) await prepare();
  } catch (e) {
    w.close();
    throw e;
  }
  w.location.href = "/auth/microsoft?t=" + encodeURIComponent(token);
  w.focus();
  $("#msSetup").classList.add("hidden");
  waitForAccount(() => w.closed, 10 * 60e3);
}

const GUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

$("#msLogin").onclick = () => guarded(async () => {
  if (state.settings.msReady) return openMsWindow();
  // No app ID yet: ask for it here instead of silently switching to the official launcher.
  $("#msSetup").classList.remove("hidden");
  $("#msSetupId").focus();
});

$("#msSetup").onsubmit = (e) => {
  e.preventDefault();
  const id = $("#msSetupId").value.trim();
  if (!GUID.test(id)) {
    toast("앱 ID 형식이 아닙니다 (xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx)", true);
    return;
  }
  guarded(() => openMsWindow(async () => {
    await api("/api/settings", { msClientId: id });
    await refresh();
  }));
};

$("#msOfficial").onclick = () => guarded(async () => {
  $("#msSetup").classList.add("hidden");
  const res = await api("/api/accounts/official", {});
  $("#msLogin").disabled = true;
  $("#msWait").classList.remove("hidden");
  if (res.opened === "download") {
    $("#msWaitTitle").textContent = "마인크래프트 런처 설치가 필요해요";
    $("#msWaitText").textContent = "열린 페이지에서 공식 런처를 설치하고 Microsoft 계정으로 로그인하세요. 로그인하면 여기에 자동으로 연결됩니다.";
  } else {
    $("#msWaitTitle").textContent = "Microsoft 로그인 대기 중…";
    $("#msWaitText").textContent = "열린 마인크래프트 런처에서 Microsoft 계정으로 로그인하세요. 로그인하면 여기에 자동으로 연결됩니다.";
  }
  waitForAccount(() => false, 15 * 60e3);
});
$("#msCancel").onclick = stopWaiting;

$("#offlineForm").onsubmit = (e) => {
  e.preventDefault();
  guarded(async () => {
    await api("/api/accounts/offline", { name: $("#offlineName").value.trim() });
    $("#offlineName").value = "";
    await refresh();
    renderAccounts();
  });
};

// ------------------------------------------------------------ launch + task
function launch(id) {
  if (!state.accounts.length) { openAccounts(); toast("먼저 계정을 추가하세요", true); return; }
  guarded(async () => {
    if (id) await api("/api/select", { profile: id });
    await api("/api/launch", { profile: id || state.selectedProfile });
    await refresh();
    if (current.page !== "home") go("home");
    pollTask();
  });
}
$("#playBtn").onclick = () => launch(state.selectedProfile);

function updatePlayButton() {
  const btn = $("#playBtn");
  const launching = task.running && task.kind === "launch";
  btn.disabled = task.running;
  $("#playLabel").textContent = launching ? (task.started ? "실행 중" : "준비 중…") : task.running ? "작업 중…" : "플레이";
}

let polling = false;
async function pollTask() {
  if (polling) return;
  polling = true;
  const startSeq = task.seq;
  try {
    for (let fails = 0; ;) {
      let t;
      try { t = await api("/api/task", undefined, 8000); fails = 0; } catch (e) {
        if (++fails > 20) throw e; // ~10 s of no answer: give up; the watchdog picks it up again
        await new Promise((r) => setTimeout(r, 500));
        continue;
      }
      t.log = t.log || [];
      const changed = t.seq !== task.seq;
      task = t;
      if (changed) renderTask();
      if (!t.running) {
        // A short job can finish before the first poll: compare sequence numbers, not "was running".
        if (t.seq !== startSeq) {
          await refresh();
          if (t.error) toast(t.error + " (설정 → 로그 보기)", true);
          else if (t.kind !== "launch") { const last = t.log[t.log.length - 1]; if (last) toast(last.text); }
        }
        $$("[data-install][data-busy]").forEach((b) => delete b.dataset.busy);
        markInstalled();
        break;
      }
      await new Promise((r) => setTimeout(r, 350));
    }
  } finally { polling = false; }
}

function renderTask() {
  task.log = task.log || [];
  const box = $("#taskBox"), pill = $("#taskPill");
  const show = task.running || (task.finished && Date.now() - new Date(task.finished) < 8000 && task.kind === "launch");
  box.classList.toggle("show", !!show && task.kind === "launch");
  const last = task.log[task.log.length - 1];
  const pct = task.total ? Math.round((task.done / task.total) * 100) : 0;
  $("#taskTitle").textContent = task.kind === "launch" ? `${task.title} 실행` : task.title;
  $("#taskPct").textContent = task.running && task.total && !task.started ? `${task.label} ${task.done}/${task.total}` : "";
  $("#taskBar").style.width = (task.started || !task.running ? 100 : pct) + "%";
  $(".bar").classList.toggle("indet", task.running && !task.total && !task.started);
  const line = $("#taskLine");
  line.textContent = task.error || (last ? last.text : "준비 중…");
  line.className = "task-line" + (task.error ? " fail" : last && last.level === "ok" && !task.running ? " ok" : "");
  pill.classList.toggle("hidden", !task.running || (current.page === "home" && task.kind === "launch"));
  const prog = task.total ? ` · ${task.label} ${task.done}/${task.total}` : "";
  $("#pillText").textContent = (task.title || "작업") + (task.total ? prog : last ? " · " + last.text : " · 준비 중…");
  updatePlayButton();
}

// ------------------------------------------------------------ boot
(async () => {
  await guarded(refresh);
  const t = await api("/api/task").catch(() => null);
  if (t) { task = t; renderTask(); if (t.running) pollTask(); }
  setInterval(() => api("/api/ping", {}).catch(() => {}), 3000);
  // Watchdog: whatever started a job (this window, a .mrpack opened with the exe, another window),
  // keep the progress on screen.
  setInterval(async () => {
    if (polling) return;
    const t = await api("/api/task", undefined, 8000).catch(() => null);
    if (t && (t.running || t.seq !== task.seq)) pollTask();
  }, 1500);
})();

// ------------------------------------------------------------ .mrpack import (button or drop anywhere)
async function importPack(file) {
  if (!file) return;
  if (!/\.mrpack$/i.test(file.name)) { toast(".mrpack 파일만 가져올 수 있어요", true); return; }
  await guarded(async () => {
    toast(`${file.name} 읽는 중…`);
    const res = await fetch("/api/modpack/import", { method: "POST", headers: { "X-Bambam-Token": token, "Content-Type": "application/octet-stream" }, body: file });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.error || res.statusText);
    toast(`${file.name} 가져오는 중…`);
    pollTask();
  });
}

$("#importBtn").onclick = () => $("#packFile").click();
$("#packFile").onchange = (e) => { importPack(e.target.files[0]); e.target.value = ""; };

let dragDepth = 0;
const hasFiles = (e) => [...(e.dataTransfer?.types || [])].includes("Files");
window.addEventListener("dragenter", (e) => { if (!hasFiles(e)) return; e.preventDefault(); dragDepth++; $("#drop").classList.remove("hidden"); });
window.addEventListener("dragleave", (e) => { if (!hasFiles(e)) return; if (--dragDepth <= 0) { dragDepth = 0; $("#drop").classList.add("hidden"); } });
window.addEventListener("dragover", (e) => { if (hasFiles(e)) e.preventDefault(); });
window.addEventListener("drop", (e) => {
  if (!hasFiles(e)) return;
  e.preventDefault();
  dragDepth = 0;
  $("#drop").classList.add("hidden");
  importPack(e.dataTransfer.files[0]);
});
