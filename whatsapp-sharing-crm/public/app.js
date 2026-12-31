const TOKEN_KEY = 'pulsewa_auth_token';

const state = {
  token: localStorage.getItem(TOKEN_KEY) || '',
  user: null,
  impersonatedBy: null,
  devUsers: [],
  devAudit: [],
  devActiveSessions: 0,
  view: 'dashboard',
  mode: 'demo',
  range: 14,
  settings: {},
  stages: [],
  tagPalette: {},
  waStatus: { state: 'idle' },
  analytics: null,
  conversations: [],
  allConversations: [],
  activeChatId: null,
  activeChat: null,
  templates: [],
  campaigns: [],
  autoReplies: [],
  filters: { q: '', bucket: 'all', stage: 'all', tag: 'all' },
  selectedRecipients: new Set(),
  pipelineView: 'board',
  drawerOpen: true,
};

const socket = io({
  autoConnect: false,
  auth: (cb) => cb({ token: state.token }),
});

function syncSocketAuth() {
  if (state.token) {
    socket.auth = { token: state.token };
    if (!socket.connected) socket.connect();
    else {
      socket.disconnect();
      socket.connect();
    }
  } else if (socket.connected) {
    socket.disconnect();
  }
}

const $ = (sel) => document.querySelector(sel);
const $$ = (sel) => Array.from(document.querySelectorAll(sel));

function esc(value = '') {
  return String(value)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function formatINR(num) {
  const n = Number(num || 0);
  return '₹' + n.toLocaleString('en-IN');
}

function initials(name = '') {
  const parts = String(name).trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return '?';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

function relTime(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  const diffMin = Math.floor((Date.now() - d.getTime()) / 60000);
  if (diffMin < 1) return 'now';
  if (diffMin < 60) return `${diffMin}m`;
  if (diffMin < 60 * 24) return d.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hour12: false });
  return d.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
}

function stageInfo(key) {
  return state.stages.find((s) => s.key === key) || { key, label: key || 'New', color: '#64748b' };
}

function toast(msg, isError = false) {
  const el = document.createElement('div');
  el.className = `toast${isError ? ' error' : ''}`;
  el.textContent = msg;
  $('#toastHost').appendChild(el);
  setTimeout(() => el.remove(), 3400);
}

function setToken(token) {
  state.token = token || '';
  if (state.token) localStorage.setItem(TOKEN_KEY, state.token);
  else localStorage.removeItem(TOKEN_KEY);
  syncSocketAuth();
}

function showAuthOverlay(portal = 'user') {
  $('#authOverlay').classList.remove('hidden');
  switchAuthTab(portal);
}

function hideAuthOverlay() {
  $('#authOverlay').classList.add('hidden');
}

function switchAuthTab(portal = 'user') {
  const isDev = portal === 'dev';
  $('#tabUserLogin').classList.toggle('active', !isDev);
  $('#tabUserLogin').setAttribute('aria-selected', String(!isDev));
  $('#tabDevLogin').classList.toggle('active', isDev);
  $('#tabDevLogin').setAttribute('aria-selected', String(isDev));
  $('#userLoginForm').classList.toggle('hidden', isDev);
  $('#devLoginForm').classList.toggle('hidden', !isDev);
  $('#authCard').classList.toggle('dev-mode', isDev);
  $('#authPortalSubtitle').textContent = isDev
    ? 'Developer portal — accounts, roles & teams'
    : 'Tuition & WhatsApp workspace';
  $('#userLoginError').classList.add('hidden');
  $('#devLoginError').classList.add('hidden');
}

async function api(url, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (state.token && !headers.Authorization) {
    headers.Authorization = `Bearer ${state.token}`;
  }
  if (opts.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  const res = await fetch(url, {
    ...opts,
    headers,
  });
  const data = await res.json().catch(() => ({}));
  if (res.status === 401 && !url.startsWith('/api/auth/')) {
    setToken('');
    state.user = null;
    showAuthOverlay('user');
    throw new Error(data.error || 'Session expired — please sign in again.');
  }
  if (!res.ok) throw new Error(data.error || `Request failed (${res.status})`);
  return data;
}

function toWaLink(phoneOrJid, text = '') {
  const digits = String(phoneOrJid || '').split('@')[0].replace(/\D/g, '');
  const normalized = digits.length === 10 ? `91${digits}` : digits;
  return `https://wa.me/${normalized}${text ? `?text=${encodeURIComponent(text)}` : ''}`;
}

function renderTemplateText(body, contact) {
  const link = $('#cmpShareLink')?.value || state.settings.defaultShareLink || '';
  return String(body || '')
    .replaceAll('{{name}}', (contact?.name || 'there').split(' ')[0])
    .replaceAll('{{full_name}}', contact?.name || 'there')
    .replaceAll('{{company}}', contact?.company || 'your team')
    .replaceAll('{{agent}}', contact?.owner || state.settings.defaultAgent || 'Team')
    .replaceAll('{{link}}', link);
}

// Navigation
const VIEW_TITLES = {
  dashboard: 'Dashboard',
  tuition: 'Tuition Hub',
  inbox: 'Conversations Inbox',
  pipeline: 'Contacts & Pipeline',
  sharing: 'Share & Templates',
  autoreplies: 'Auto-Replies',
  connect: 'WhatsApp Web Login',
  teams: 'Team Workspace',
  dev: 'Developer Console',
};

function switchView(view) {
  const role = state.user?.role;
  if (view === 'dev' && role !== 'dev') {
    view = 'dashboard';
  }
  if (view === 'teams' && role !== 'dev' && role !== 'admin') {
    view = 'dashboard';
  }
  state.view = view;
  $$('.nav-item').forEach((btn) => btn.classList.toggle('active', btn.dataset.view === view));
  $$('.view').forEach((sec) => sec.classList.toggle('active', sec.id === `view-${view}`));
  $('#pageTitle').textContent = VIEW_TITLES[view] || 'PulseWA';
  $('#rangeControl').classList.toggle('hidden', view !== 'dashboard');
  const canExport = role === 'dev' || role === 'admin' || state.user?.permissions?.canExport !== false;
  $('#exportCsvBtn').classList.toggle('hidden', view !== 'dashboard' || !canExport);
  $('#sidebar').classList.remove('open');

  if (view === 'dashboard') refreshAnalytics();
  if (view === 'tuition') refreshTuition();
  if (view === 'inbox') refreshConversations();
  if (view === 'pipeline') renderPipeline();
  if (view === 'sharing') renderSharing();
  if (view === 'autoreplies') refreshAutoReplies();
  if (view === 'connect') renderWaStatus();
  if (view === 'teams') refreshTeamsView();
  if (view === 'dev') refreshDevConsole();
}

let pendingSignatureDataUrl = undefined;

function syncMyAccSigPreview(dataUrl) {
  const img = $('#myAccSigImg');
  const empty = $('#myAccSigEmpty');
  const clearBtn = $('#myAccClearSigBtn');
  if (!img || !empty || !clearBtn) return;
  if (dataUrl) {
    img.src = dataUrl;
    img.classList.remove('hidden');
    empty.classList.add('hidden');
    clearBtn.classList.remove('hidden');
  } else {
    img.removeAttribute('src');
    img.classList.add('hidden');
    empty.classList.remove('hidden');
    clearBtn.classList.add('hidden');
  }
}

function renderDashAccountBlock() {
  const host = $('#dashAccountBlock');
  const u = state.user;
  if (!host || !u) return;
  const role = u.role === 'dev' ? 'dev' : u.role === 'admin' ? 'admin' : 'user';
  const isDev = role === 'dev';
  const isAdmin = role === 'admin';
  const initial = String(u.displayName || u.username || 'U').trim().charAt(0).toUpperCase() || 'U';
  const teamLabel = (state.teams || []).find((t) => t.id === u.teamId)?.name || 'Main Team';
  const metaParts = [`@${esc(u.username)}`, `Team: <strong>${esc(teamLabel)}</strong>`];
  if (u.address) metaParts.push(esc(u.address));
  if (u.hasSignature) metaParts.push('<span class="class-fee-badge">Signature saved</span>');
  host.innerHTML = `
    <div class="dash-acc-left">
      <div class="dash-acc-avatar">${esc(initial)}</div>
      <div>
        <div class="dash-acc-name">
          <span>${esc(u.displayName || u.username)}</span>
          <span class="role-badge${isDev ? ' dev' : isAdmin ? ' admin' : ''}">${isDev ? 'DEV' : isAdmin ? 'ADMIN' : 'USER'}</span>
        </div>
        <div class="dash-acc-meta">${metaParts.join(' · ')}</div>
      </div>
    </div>
    <div class="dash-acc-actions">
      <button type="button" class="btn btn-ghost btn-sm" id="dashMyAccBtn">My Account</button>
      ${(isDev || isAdmin) ? '<button type="button" class="btn btn-ghost btn-sm" id="dashTeamBtn">Team Workspace</button>' : ''}
      ${isDev ? '<button type="button" class="btn dev-pill-btn btn-sm" id="dashDevConsoleBtn">Developer Console</button>' : ''}
      <button type="button" class="btn btn-ghost btn-sm" style="color:var(--danger)" id="dashSignOutBtn">Sign Out</button>
    </div>
  `;
  $('#dashMyAccBtn')?.addEventListener('click', openMyAccountModal);
  $('#dashTeamBtn')?.addEventListener('click', () => switchView('teams'));
  $('#dashDevConsoleBtn')?.addEventListener('click', () => switchView('dev'));
  $('#dashSignOutBtn')?.addEventListener('click', () => $('#logoutBtn')?.click());
}

function openMyAccountModal() {
  const u = state.user;
  if (!u) return;
  const role = u.role === 'dev' ? 'dev' : u.role === 'admin' ? 'admin' : 'user';
  const isDev = role === 'dev';
  const initial = String(u.displayName || u.username || 'U').trim().charAt(0).toUpperCase() || 'U';
  const teamLabel = (state.teams || []).find((t) => t.id === u.teamId)?.name || 'Unassigned';
  $('#myAccountSummary').innerHTML = `
    <div class="dash-acc-avatar">${esc(initial)}</div>
    <div>
      <div class="dash-acc-name">
        <span>${esc(u.displayName || u.username)}</span>
        <span class="role-badge${isDev ? ' dev' : role === 'admin' ? ' admin' : ''}">${role.toUpperCase()}</span>
      </div>
      <div class="dash-acc-meta">@${esc(u.username)} · Team: ${esc(teamLabel)}</div>
    </div>
  `;
  $('#myAccDisplayName').value = u.displayName || u.username;
  $('#myAccAddress').value = u.address || '';
  $('#myAccCurrentPw').value = '';
  $('#myAccNewPw').value = '';
  const fileEl = $('#myAccSigFile');
  if (fileEl) fileEl.value = '';
  pendingSignatureDataUrl = undefined;
  syncMyAccSigPreview(u.signatureDataUrl || '');
  $('#myAccOpenDevBtn')?.classList.toggle('hidden', !isDev);
  $('#myAccountModal').classList.remove('hidden');
}

function renderUserUi() {
  const u = state.user;
  if (!u) return;
  const role = u.role === 'dev' ? 'dev' : u.role === 'admin' ? 'admin' : 'user';
  const isDev = role === 'dev';
  const isAdmin = role === 'admin';
  const isPrivileged = isDev || isAdmin;
  $('#currentUserName').textContent = u.displayName || u.username;
  $('#currentUserHandle').textContent = `@${u.username}`;
  const avatarEl = $('#taskbarAvatar');
  if (avatarEl) avatarEl.textContent = String(u.displayName || u.username || 'U').trim().charAt(0).toUpperCase() || 'U';
  const roleEl = $('#currentUserRole');
  roleEl.textContent = isDev ? 'DEV' : isAdmin ? 'ADMIN' : 'USER';
  roleEl.className = `role-badge${isDev ? ' dev' : isAdmin ? ' admin' : ''}`;
  const adminLabel = $('#navAdminLabel');
  if (adminLabel) adminLabel.classList.toggle('hidden', !isPrivileged);
  const navTeams = $('#nav-teams');
  if (navTeams) navTeams.classList.toggle('hidden', !isPrivileged);
  $('#nav-dev').classList.toggle('hidden', !isDev);

  const banner = $('#impersonationBanner');
  if (state.impersonatedBy) {
    banner.classList.remove('hidden');
    $('#impersonationText').textContent = `Viewing workspace as "${u.displayName}" (@${u.username}) — signed in from @${state.impersonatedBy.username}`;
  } else {
    banner.classList.add('hidden');
  }

  renderDashAccountBlock();

  // Enforce permission hints on UI buttons
  const canExport = isPrivileged || u.permissions?.canExport !== false;
  const canAr = isPrivileged || u.permissions?.canManageAutoReplies !== false;
  const canBroadcast = isPrivileged || u.permissions?.canBroadcast !== false;
  const canWa = isPrivileged || u.permissions?.canConnectWA !== false;
  $('#exportCsvBtn').classList.toggle('hidden', state.view !== 'dashboard' || !canExport);
  const jsonExport = document.querySelector('a[href^="/api/export/conversations.json"]');
  if (jsonExport) {
    jsonExport.href = `/api/export/conversations.json?token=${encodeURIComponent(state.token)}`;
    jsonExport.classList.toggle('hidden', !canExport);
  }
  const addArBtn = $('#addAutoReplyBtn');
  if (addArBtn) addArBtn.disabled = !canAr;
  const runShareBtn = $('#runShareBtn');
  if (runShareBtn) runShareBtn.disabled = !canBroadcast;
  const waConnectBtn = $('#waConnectBtn');
  if (waConnectBtn) waConnectBtn.disabled = !canWa;
}

// Bootstrap & Refreshers
async function bootstrap() {
  if (!state.token) {
    showAuthOverlay('user');
    return;
  }
  const data = await api(`/api/bootstrap?range=${state.range}`);
  state.user = data.user || null;
  state.impersonatedBy = data.impersonatedBy || null;
  state.mode = data.mode;
  state.settings = data.settings || {};
  state.stages = data.stages || [];
  state.tagPalette = data.tagPalette || {};
  state.waStatus = data.waStatus || { state: 'idle' };
  state.analytics = data.analytics;
  state.templates = data.templates || [];
  state.campaigns = data.campaigns || [];
  state.autoReplies = data.autoReplies || [];
  state.teams = data.teams || [];
  state.myTeam = data.myTeam || null;

  hideAuthOverlay();
  syncSocketAuth();
  renderUserUi();
  populateStaticSelects();
  renderModeUi();
  renderWaStatus();
  renderDashboard();
  await refreshConversations();
  renderSharing();
  renderAutoReplies();
  if (state.user?.role === 'dev' && state.view === 'dev') {
    await refreshDevConsole();
  } else if ((state.user?.role === 'admin' || state.user?.role === 'dev') && state.view === 'teams') {
    await refreshTeamsView();
  }
}

function populateStaticSelects() {
  const stageOpts = state.stages.map((s) => `<option value="${esc(s.key)}">${esc(s.label)}</option>`).join('');
  $('#inboxStageFilter').innerHTML = `<option value="all">All stages</option>${stageOpts}`;
  $('#newContactStage').innerHTML = stageOpts;

  const tagNames = Object.keys(state.tagPalette);
  $('#inboxTagFilter').innerHTML = `<option value="all">All tags</option>${tagNames.map((t) => `<option value="${esc(t)}">${esc(t)}</option>`).join('')}`;

  $('#settingShareLink').value = state.settings.defaultShareLink || '';
  $('#settingDelayMs').value = state.settings.safeDelayMs || 2500;
  $('#cmpShareLink').value = state.settings.defaultShareLink || '';
}

function renderModeUi() {
  const isLive = state.mode === 'live';
  $('#modeDemoBtn').classList.toggle('active', !isLive);
  $('#modeLiveBtn').classList.toggle('active', isLive);
  $('#modePill').textContent = isLive ? 'Live WhatsApp Web' : 'Demo data';
  $('#modePill').classList.toggle('live', isLive);
  $('#composerModeHint').textContent = isLive
    ? (state.waStatus.state === 'connected' ? 'Sends directly via WhatsApp Web' : 'Connect WhatsApp Web to send live')
    : 'Demo reply (saved locally)';
}

async function refreshAnalytics() {
  state.analytics = await api(`/api/analytics?mode=${state.mode}&range=${state.range}`);
  renderDashboard();
}

async function refreshConversations() {
  const params = new URLSearchParams({ mode: state.mode, ...state.filters });
  const [filteredRes, allRes] = await Promise.all([
    api(`/api/conversations?${params.toString()}`),
    api(`/api/conversations?mode=${state.mode}`),
  ]);
  state.conversations = filteredRes.items || [];
  state.allConversations = allRes.items || [];

  const totalUnread = state.allConversations.reduce((s, c) => s + (c.unreadCount || 0), 0);
  const badge = $('#unreadBadge');
  badge.textContent = totalUnread;
  badge.classList.toggle('hidden', totalUnread === 0);

  renderChatList();
  if (state.view === 'pipeline') renderPipeline();
  if (state.view === 'sharing') renderRecipientGrid();
}

async function refreshTemplatesAndCampaigns() {
  const [tRes, cRes] = await Promise.all([api('/api/templates'), api('/api/campaigns')]);
  state.templates = tRes.items || [];
  state.campaigns = cRes.items || [];
  renderSharing();
}

// Dashboard Rendering
function renderDashboard() {
  const a = state.analytics;
  if (!a) return;
  const k = a.kpis;
  const msgDelta = k.messageDeltaPct === null ? '' : `<span class="delta ${k.messageDeltaPct >= 0 ? 'up' : 'warn'}">${k.messageDeltaPct >= 0 ? '+' : ''}${k.messageDeltaPct}% vs prev</span>`;
  const respDelta = k.responseDeltaMin === null ? '' : `<span class="delta ${k.responseDeltaMin <= 0 ? 'up' : 'warn'}">${k.responseDeltaMin > 0 ? '+' : ''}${k.responseDeltaMin}m</span>`;

  $('#kpiGrid').innerHTML = `
    <div class="kpi-card">
      <div class="kpi-label">Messages (${a.rangeDays}d)</div>
      <div class="kpi-value">${k.totalMessages}</div>
      <div class="kpi-meta">${k.inboundMessages} in · ${k.outboundMessages} out ${msgDelta}</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Avg First Response</div>
      <div class="kpi-value">${k.avgFirstResponseMin}m</div>
      <div class="kpi-meta">${k.under5MinPct}% under 5 min ${respDelta}</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Conversations</div>
      <div class="kpi-value">${k.totalConversations}</div>
      <div class="kpi-meta"><span class="delta ${k.needsReplyCount > 0 ? 'warn' : 'up'}">${k.needsReplyCount} need reply</span> · ${k.unreadConversations} unread</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Open Pipeline</div>
      <div class="kpi-value">${formatINR(k.pipelineValue)}</div>
      <div class="kpi-meta">Won: ${formatINR(k.wonValue)} (${k.conversionRate}%)</div>
    </div>
  `;

  renderVolumeChart(a.dailySeries);
  renderPipelineBars(a.pipeline);
  renderHeatmap(a.hourlyHeatmap);
  renderResponseBuckets(a.responseBuckets);
  renderTopContacts(a.topContacts);
  renderTagsAndAgents(a.tagBreakdown, a.agentWorkload);
}

function renderVolumeChart(series) {
  const wrap = $('#volumeChart');
  if (!series || !series.length) {
    wrap.innerHTML = '<p class="panel-sub">No messages yet in this window.</p>';
    return;
  }
  const width = Math.max(520, series.length * 36);
  const height = 210;
  const pad = { top: 14, right: 12, bottom: 28, left: 32 };
  const innerW = width - pad.left - pad.right;
  const innerH = height - pad.top - pad.bottom;
  const maxVal = Math.max(4, ...series.map((d) => Math.max(d.inbound, d.outbound)));
  const slot = innerW / series.length;
  const barW = Math.min(14, Math.max(5, slot * 0.32));

  const gridLines = [0, 0.5, 1].map((f) => {
    const y = pad.top + innerH * (1 - f);
    const val = Math.round(maxVal * f);
    return `
      <line x1="${pad.left}" x2="${width - pad.right}" y1="${y}" y2="${y}" stroke="#ebeeeb" stroke-dasharray="3 3" />
      <text x="${pad.left - 6}" y="${y + 4}" text-anchor="end" font-size="10.5" fill="#667781" font-family="JetBrains Mono, monospace">${val}</text>
    `;
  }).join('');

  const bars = series.map((d, i) => {
    const cx = pad.left + i * slot + slot / 2;
    const hIn = (d.inbound / maxVal) * innerH;
    const hOut = (d.outbound / maxVal) * innerH;
    const showLabel = series.length <= 14 || i % 2 === 0;
    return `
      <g class="chart-col" data-tip="${esc(`${d.label}: ${d.inbound} in · ${d.outbound} out`)}">
        <rect x="${cx - slot / 2}" y="${pad.top}" width="${slot}" height="${innerH}" fill="transparent" />
        <rect x="${cx - barW - 1}" y="${pad.top + innerH - hIn}" width="${barW}" height="${Math.max(0, hIn)}" rx="3" fill="#008069" />
        <rect x="${cx + 1}" y="${pad.top + innerH - hOut}" width="${barW}" height="${Math.max(0, hOut)}" rx="3" fill="#0ea5e9" />
        ${showLabel ? `<text x="${cx}" y="${height - 8}" text-anchor="middle" font-size="10" fill="#667781" font-family="JetBrains Mono, monospace">${esc(d.label.split(' ')[0])}</text>` : ''}
      </g>
    `;
  }).join('');

  wrap.innerHTML = `<svg viewBox="0 0 ${width} ${height}" width="100%" style="min-width:460px;height:210px;display:block">${gridLines}${bars}</svg>`;

  const tip = document.createElement('div');
  tip.className = 'chart-tooltip hidden';
  wrap.appendChild(tip);

  wrap.querySelectorAll('.chart-col').forEach((g) => {
    g.addEventListener('mouseenter', () => {
      tip.textContent = g.dataset.tip;
      tip.classList.remove('hidden');
    });
    g.addEventListener('mousemove', (e) => {
      const rect = wrap.getBoundingClientRect();
      tip.style.left = `${Math.min(rect.width - 150, e.clientX - rect.left + 10)}px`;
      tip.style.top = `${Math.max(0, e.clientY - rect.top - 32)}px`;
    });
    g.addEventListener('mouseleave', () => tip.classList.add('hidden'));
  });
}

function renderPipelineBars(pipeline = []) {
  const maxCount = Math.max(1, ...pipeline.map((p) => p.count));
  $('#pipelineChart').innerHTML = pipeline.map((p) => `
    <div class="bar-row">
      <div class="bar-label">${esc(p.label)}</div>
      <div class="bar-track"><div class="bar-fill" style="width:${(p.count / maxCount) * 100}%;background:${p.color}"></div></div>
      <div class="bar-stat">${p.count} · ${p.sharePct}%</div>
    </div>
  `).join('');
}

function renderHeatmap(matrix = []) {
  const days = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  const maxVal = Math.max(1, ...matrix.flat());
  const shades = ['#edf1ee', '#c7e8df', '#79c9b6', '#219b82', '#006b56'];

  let html = '<div class="heatmap-grid"><div></div>';
  for (let h = 0; h < 24; h++) {
    html += `<div class="hm-hour">${h % 3 === 0 ? h : ''}</div>`;
  }
  matrix.forEach((row, rIdx) => {
    html += `<div class="hm-label">${days[rIdx]}</div>`;
    row.forEach((val, hIdx) => {
      const level = val === 0 ? 0 : Math.min(4, Math.ceil((val / maxVal) * 4));
      html += `<div class="hm-cell" style="background:${shades[level]}" title="${days[rIdx]} ${String(hIdx).padStart(2, '0')}:00 — ${val} inbound"></div>`;
    });
  });
  html += '</div>';
  $('#heatmapChart').innerHTML = html;
}

function renderResponseBuckets(buckets = []) {
  const maxCount = Math.max(1, ...buckets.map((b) => b.count));
  $('#responseChart').innerHTML = buckets.map((b) => `
    <div class="bar-row">
      <div class="bar-label">${esc(b.label)}</div>
      <div class="bar-track"><div class="bar-fill" style="width:${(b.count / maxCount) * 100}%;background:#008069"></div></div>
      <div class="bar-stat">${b.count}</div>
    </div>
  `).join('');
}

function renderTopContacts(contacts = []) {
  const body = $('#topContactsBody');
  if (!contacts.length) {
    body.innerHTML = '<tr><td colspan="4" style="color:var(--muted)">No conversations yet.</td></tr>';
    return;
  }
  body.innerHTML = contacts.map((c) => {
    const s = stageInfo(c.stage);
    return `
      <tr class="clickable" data-open-chat="${esc(c.id)}">
        <td><strong>${esc(c.name)}</strong><div style="font-size:11.5px;color:var(--muted)">${esc(c.company)}</div></td>
        <td><span class="stage-badge"><i style="background:${s.color}"></i>${esc(s.label)}</span></td>
        <td class="num">${c.recentMessages}</td>
        <td class="num">${formatINR(c.dealValue)}</td>
      </tr>
    `;
  }).join('');
  body.querySelectorAll('[data-open-chat]').forEach((row) => {
    row.addEventListener('click', () => openConversation(row.dataset.openChat));
  });
}

function renderTagsAndAgents(tags = [], agents = []) {
  $('#tagBars').innerHTML = tags.length
    ? tags.map((t) => `<span class="tag-pill"><span class="dot" style="background:${state.tagPalette[t.tag] || '#64748b'}"></span>${esc(t.tag)} <strong style="font-family:var(--font-mono)">${t.count}</strong></span>`).join('')
    : '<span class="panel-sub">No tags applied yet.</span>';

  $('#agentList').innerHTML = agents.map((ag) => `
    <div class="agent-row">
      <div class="agent-name"><span class="agent-avatar">${esc(initials(ag.agent))}</span>${esc(ag.agent)}</div>
      <div class="agent-metrics">${ag.chats} chats · ${ag.avgResponseMin || 0}m avg</div>
    </div>
  `).join('');
}

// Inbox Rendering
function renderChatList() {
  const listEl = $('#chatList');
  if (!state.conversations.length) {
    listEl.innerHTML = `<div style="padding:24px 16px;text-align:center;color:var(--muted);font-size:12.5px">No matching conversations.<br>${state.mode === 'live' && state.waStatus.state !== 'connected' ? 'Link WhatsApp Web QR to sync live chats.' : 'Try adjusting filters.'}</div>`;
    return;
  }

  listEl.innerHTML = state.conversations.map((c) => {
    const isActive = c.id === state.activeChatId;
    return `
      <div class="chat-item${isActive ? ' active' : ''}" data-chat-id="${esc(c.id)}">
        <div class="avatar">${esc(initials(c.name))}</div>
        <div class="chat-item-body">
          <div class="chat-item-top">
            <span class="chat-name">${c.starred ? '★ ' : ''}${esc(c.name)}</span>
            <span class="chat-time">${esc(relTime(c.lastMessageAt))}</span>
          </div>
          <div class="chat-snippet">${c.lastMessageFromMe ? 'You: ' : ''}${esc(c.lastMessageText || 'No messages yet')}</div>
          <div class="chat-item-foot">
            <div class="chat-mini-tags">
              ${(c.tags || []).slice(0, 2).map((t) => `<span class="mini-tag">${esc(t)}</span>`).join('')}
            </div>
            ${c.unreadCount > 0 ? `<span class="unread-dot">${c.unreadCount}</span>` : ''}
          </div>
        </div>
      </div>
    `;
  }).join('');

  listEl.querySelectorAll('.chat-item').forEach((el) => {
    el.addEventListener('click', () => openConversation(el.dataset.chatId));
  });
}

async function openConversation(chatId) {
  if (state.view !== 'inbox') switchView('inbox');
  state.activeChatId = chatId;
  try {
    const chat = await api(`/api/conversations/${encodeURIComponent(chatId)}?mode=${state.mode}`);
    state.activeChat = chat;
    $('#inboxLayout').classList.add('chat-open');
    renderThread();
    renderDrawer();

    if (chat.unreadCount > 0) {
      chat.unreadCount = 0;
      api(`/api/conversations/${encodeURIComponent(chatId)}`, {
        method: 'PATCH',
        body: JSON.stringify({ mode: state.mode, unreadCount: 0 }),
      }).then(() => refreshConversations()).catch(() => {});
    } else {
      refreshConversations();
    }
  } catch (err) {
    toast(`Could not load conversation: ${err.message}`, true);
  }
}

function renderThread() {
  const chat = state.activeChat;
  if (!chat) {
    $('#threadEmpty').classList.remove('hidden');
    $('#threadActive').classList.add('hidden');
    return;
  }
  $('#threadEmpty').classList.add('hidden');
  $('#threadActive').classList.remove('hidden');
  const s = stageInfo(chat.stage);

  $('#threadAvatar').textContent = initials(chat.name);
  $('#threadName').textContent = chat.name;
  $('#threadStageBadge').innerHTML = `<span class="stage-badge"><i style="background:${s.color}"></i>${esc(s.label)}</span>`;
  $('#threadPhone').textContent = `${chat.phone || ''}${chat.company ? ' · ' + chat.company : ''}`;

  const starBtn = $('#toggleStarBtn');
  starBtn.textContent = chat.starred ? '★' : '☆';
  starBtn.classList.toggle('starred', Boolean(chat.starred));

  $('#openWaDirectBtn').href = toWaLink(chat.phone || chat.id);

  // Template dropdown inside composer
  $('#quickTemplateSelect').innerHTML = `<option value="">Insert template…</option>${state.templates.map((t) => `<option value="${esc(t.id)}">${esc(t.name)}</option>`).join('')}`;

  const scroll = $('#messagesScroll');
  scroll.innerHTML = (chat.messages || []).map((m) => {
    const ticks = m.fromMe ? (m.status === 'read' ? '✓✓' : '✓') : '';
    const time = new Date(m.timestamp).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hour12: false });
    return `
      <div class="msg-bubble ${m.fromMe ? 'out' : 'in'}">
        <div>${esc(m.text)}</div>
        <div class="msg-foot"><span>${time}</span><span>${ticks}</span></div>
      </div>
    `;
  }).join('');
  scroll.scrollTop = scroll.scrollHeight;
}

function renderDrawer() {
  const drawer = $('#contactDrawer');
  const chat = state.activeChat;
  if (!chat || !state.drawerOpen) {
    drawer.classList.add('hidden');
    return;
  }
  drawer.classList.remove('hidden');

  const allTags = Object.keys(state.tagPalette);
  const currentTags = new Set(chat.tags || []);
  const owners = (state.settings.agents && state.settings.agents.length) ? state.settings.agents : [state.user?.displayName || 'Teacher'];

  $('#drawerBody').innerHTML = `
    <label class="field">
      <span>Display Name</span>
      <input type="text" id="drName" value="${esc(chat.name)}" />
    </label>
    <div class="form-row-2">
      <label class="field">
        <span>Company</span>
        <input type="text" id="drCompany" value="${esc(chat.company || '')}" />
      </label>
      <label class="field">
        <span>Deal Value (₹)</span>
        <input type="number" id="drValue" value="${Number(chat.dealValue || 0)}" min="0" step="500" />
      </label>
    </div>
    <div class="form-row-2">
      <label class="field">
        <span>Pipeline Stage</span>
        <select id="drStage">${state.stages.map((s) => `<option value="${esc(s.key)}"${s.key === chat.stage ? ' selected' : ''}>${esc(s.label)}</option>`).join('')}</select>
      </label>
      <label class="field">
        <span>Owner</span>
        <select id="drOwner">${owners.map((o) => `<option value="${esc(o)}"${o === chat.owner ? ' selected' : ''}>${esc(o)}</option>`).join('')}</select>
      </label>
    </div>
    <button class="btn btn-primary btn-sm" id="saveContactMetaBtn">Save CRM Fields</button>

    <div class="divider"></div>
    <div class="field">
      <span>Tags</span>
      <div class="tag-editor" id="drTagEditor">
        ${allTags.map((t) => `<button type="button" class="tag-toggle${currentTags.has(t) ? ' on' : ''}" data-tag="${esc(t)}">${esc(t)}</button>`).join('')}
      </div>
    </div>

    <div class="divider"></div>
    <div class="field">
      <span>Internal Notes</span>
      <div style="display:flex;gap:6px">
        <input type="text" id="drNoteInput" placeholder="Add call or follow-up note…" />
        <button class="btn btn-ghost btn-sm" id="addNoteBtn">Add</button>
      </div>
    </div>
    <div style="display:flex;flex-direction:column;gap:7px" id="drNotesList">
      ${(chat.notes || []).length
        ? (chat.notes || []).map((n) => `
          <div class="note-item">
            <div>${esc(n.text)}</div>
            <div class="note-meta">
              <span>${esc(n.author)} · ${esc(relTime(n.createdAt))}</span>
              <button class="text-link" style="color:var(--danger)" data-del-note="${esc(n.id)}">Delete</button>
            </div>
          </div>
        `).join('')
        : '<span class="panel-sub">No internal notes yet.</span>'}
    </div>
  `;

  $('#saveContactMetaBtn').addEventListener('click', async () => {
    const patch = {
      mode: state.mode,
      name: $('#drName').value.trim(),
      company: $('#drCompany').value.trim(),
      dealValue: Number($('#drValue').value || 0),
      stage: $('#drStage').value,
      owner: $('#drOwner').value,
    };
    state.activeChat = await api(`/api/conversations/${encodeURIComponent(chat.id)}`, {
      method: 'PATCH',
      body: JSON.stringify(patch),
    });
    renderThread();
    refreshConversations();
    toast('CRM details saved');
  });

  $('#drTagEditor').querySelectorAll('.tag-toggle').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const tag = btn.dataset.tag;
      const nextTags = new Set(state.activeChat.tags || []);
      if (nextTags.has(tag)) nextTags.delete(tag);
      else nextTags.add(tag);
      state.activeChat = await api(`/api/conversations/${encodeURIComponent(chat.id)}`, {
        method: 'PATCH',
        body: JSON.stringify({ mode: state.mode, tags: Array.from(nextTags) }),
      });
      renderDrawer();
      refreshConversations();
    });
  });

  $('#addNoteBtn').addEventListener('click', async () => {
    const text = $('#drNoteInput').value.trim();
    if (!text) return;
    const note = await api(`/api/conversations/${encodeURIComponent(chat.id)}/notes`, {
      method: 'POST',
      body: JSON.stringify({ mode: state.mode, text }),
    });
    state.activeChat.notes = [note, ...(state.activeChat.notes || [])];
    renderDrawer();
    toast('Note added');
  });

  $('#drNotesList').querySelectorAll('[data-del-note]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const noteId = btn.dataset.delNote;
      await api(`/api/conversations/${encodeURIComponent(chat.id)}/notes/${encodeURIComponent(noteId)}?mode=${state.mode}`, { method: 'DELETE' });
      state.activeChat.notes = (state.activeChat.notes || []).filter((n) => n.id !== noteId);
      renderDrawer();
    });
  });
}

async function sendCurrentMessage() {
  if (!state.activeChat) return;
  const input = $('#composerInput');
  const text = input.value.trim();
  if (!text) return;
  const btn = $('#sendMsgBtn');
  btn.disabled = true;
  try {
    const result = await api(`/api/conversations/${encodeURIComponent(state.activeChat.id)}/messages`, {
      method: 'POST',
      body: JSON.stringify({ mode: state.mode, text }),
    });
    input.value = '';
    if (!state.activeChat.messages.some((m) => m.id === result.message.id)) {
      state.activeChat.messages.push(result.message);
    }
    renderThread();
    refreshConversations();
  } catch (err) {
    toast(err.message, true);
  } finally {
    btn.disabled = false;
  }
}

// Pipeline Rendering
function renderPipeline() {
  const chats = state.allConversations;
  const totalVal = chats.filter((c) => c.stage !== 'lost').reduce((s, c) => s + Number(c.dealValue || 0), 0);
  $('#pipelineSummaryText').textContent = `${chats.length} contacts · Active pipeline ${formatINR(totalVal)}`;

  const isBoard = state.pipelineView === 'board';
  $('#pipelineBoard').classList.toggle('hidden', !isBoard);
  $('#pipelineTableWrap').classList.toggle('hidden', isBoard);

  if (isBoard) {
    $('#pipelineBoard').innerHTML = state.stages.map((st) => {
      const items = chats.filter((c) => c.stage === st.key);
      const sum = items.reduce((s, c) => s + Number(c.dealValue || 0), 0);
      return `
        <div class="kanban-col">
          <div class="kanban-head">
            <span><i style="background:${st.color}"></i>${esc(st.label)}</span>
            <span class="kanban-sum">${items.length} · ${formatINR(sum)}</span>
          </div>
          ${items.map((c) => `
            <div class="deal-card" data-open-chat="${esc(c.id)}">
              <div class="deal-name">${esc(c.name)}</div>
              <div class="deal-co">${esc(c.company || c.phone)}</div>
              <div class="deal-foot">
                <span>${formatINR(c.dealValue)}</span>
                <span style="color:var(--muted)">${esc(c.owner)}</span>
              </div>
            </div>
          `).join('') || '<span class="panel-sub" style="padding:8px 2px">No deals</span>'}
        </div>
      `;
    }).join('');
    $('#pipelineBoard').querySelectorAll('[data-open-chat]').forEach((el) => {
      el.addEventListener('click', () => openConversation(el.dataset.openChat));
    });
  } else {
    $('#pipelineTableBody').innerHTML = chats.map((c) => {
      const s = stageInfo(c.stage);
      return `
        <tr>
          <td><strong>${esc(c.name)}</strong><div style="font-size:11.5px;color:var(--muted);font-family:var(--font-mono)">${esc(c.phone)}</div></td>
          <td>${esc(c.company || '—')}</td>
          <td><span class="stage-badge"><i style="background:${s.color}"></i>${esc(s.label)}</span></td>
          <td>${esc(c.owner)}</td>
          <td>${(c.tags || []).map((t) => `<span class="mini-tag">${esc(t)}</span>`).join(' ')}</td>
          <td class="num">${formatINR(c.dealValue)}</td>
          <td><button class="text-link" data-open-chat="${esc(c.id)}">Open &rarr;</button></td>
        </tr>
      `;
    }).join('');
    $('#pipelineTableBody').querySelectorAll('[data-open-chat]').forEach((el) => {
      el.addEventListener('click', () => openConversation(el.dataset.openChat));
    });
  }
}

// Sharing & Templates
function renderSharing() {
  $('#cmpTemplateSelect').innerHTML = `<option value="">Custom message</option>${state.templates.map((t) => `<option value="${esc(t.id)}">${esc(t.name)}</option>`).join('')}`;
  if (!$('#cmpBody').value && state.templates[0]) {
    $('#cmpBody').value = state.templates[0].body;
  }
  renderRecipientGrid();
  updateSharePreview();

  $('#templateList').innerHTML = state.templates.map((t) => `
    <div class="tpl-card">
      <div class="tpl-top">
        <span class="tpl-name">${esc(t.name)}</span>
        <span class="tpl-cat">${esc(t.category)} · ${t.usageCount || 0} uses</span>
      </div>
      <div class="tpl-body">${esc(t.body)}</div>
      <div class="tpl-actions">
        <button class="btn btn-ghost btn-sm" data-use-tpl="${esc(t.id)}">Use in Share</button>
        <button class="btn btn-ghost btn-sm" data-edit-tpl="${esc(t.id)}">Edit</button>
        <button class="btn btn-ghost btn-sm" style="color:var(--danger)" data-del-tpl="${esc(t.id)}">Delete</button>
      </div>
    </div>
  `).join('');

  $('#templateList').querySelectorAll('[data-use-tpl]').forEach((b) => {
    b.addEventListener('click', () => {
      const tpl = state.templates.find((t) => t.id === b.dataset.useTpl);
      if (!tpl) return;
      $('#cmpTemplateSelect').value = tpl.id;
      $('#cmpBody').value = tpl.body;
      updateSharePreview();
    });
  });

  $('#templateList').querySelectorAll('[data-edit-tpl]').forEach((b) => {
    b.addEventListener('click', () => openTemplateModal(state.templates.find((t) => t.id === b.dataset.editTpl)));
  });

  $('#templateList').querySelectorAll('[data-del-tpl]').forEach((b) => {
    b.addEventListener('click', async () => {
      await api(`/api/templates/${encodeURIComponent(b.dataset.delTpl)}`, { method: 'DELETE' });
      refreshTemplatesAndCampaigns();
      toast('Template deleted');
    });
  });

  $('#campaignList').innerHTML = state.campaigns.length
    ? state.campaigns.slice(0, 6).map((c) => `
      <div class="cmp-card">
        <div class="tpl-top">
          <span class="tpl-name">${esc(c.name)}</span>
          <span class="tpl-cat">${c.method === 'wa_link' ? 'wa.me links' : 'WA Web'}</span>
        </div>
        <div class="cmp-stats">${c.sentCount}/${c.totalRecipients} sent · ${c.segment} · ${relTime(c.createdAt)}</div>
      </div>
    `).join('')
    : '<span class="panel-sub">No campaigns sent yet.</span>';
}

function renderRecipientGrid() {
  const validIds = new Set(state.allConversations.map((c) => c.id));
  for (const id of state.selectedRecipients) {
    if (!validIds.has(id)) state.selectedRecipients.delete(id);
  }
  $('#recipientGrid').innerHTML = state.allConversations.map((c) => `
    <label class="rec-chip">
      <input type="checkbox" value="${esc(c.id)}"${state.selectedRecipients.has(c.id) ? ' checked' : ''} />
      <span style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(c.name)}</span>
    </label>
  `).join('') || '<span class="panel-sub">No contacts in this workspace yet.</span>';

  $('#recipientGrid').querySelectorAll('input[type="checkbox"]').forEach((cb) => {
    cb.addEventListener('change', () => {
      if (cb.checked) state.selectedRecipients.add(cb.value);
      else state.selectedRecipients.delete(cb.value);
      $('#selectedCount').textContent = state.selectedRecipients.size;
      updateSharePreview();
    });
  });
  $('#selectedCount').textContent = state.selectedRecipients.size;
}

function updateSharePreview() {
  const firstId = Array.from(state.selectedRecipients)[0];
  const contact = state.allConversations.find((c) => c.id === firstId) || state.allConversations[0] || {
    name: 'Parent',
    company: '',
    owner: state.settings.defaultAgent || state.user?.displayName || 'Teacher',
  };
  $('#cmpPreviewText').textContent = renderTemplateText($('#cmpBody').value, contact);
}

function openTemplateModal(tpl = null) {
  const form = $('#templateForm');
  form.reset();
  form.id.value = tpl?.id || '';
  form.name.value = tpl?.name || '';
  form.category.value = tpl?.category || 'Sales';
  form.body.value = tpl?.body || '';
  $('#tplModalTitle').textContent = tpl ? 'Edit Template' : 'New Template';
  $('#templateModal').classList.remove('hidden');
}

// WhatsApp Web Login Status Rendering
function renderWaStatus() {
  const s = state.waStatus || { state: 'idle' };
  const labelMap = {
    idle: 'Not connected',
    connecting: 'Connecting…',
    qr_ready: 'Scan QR Code',
    connected: 'Connected',
    reconnecting: 'Reconnecting…',
    logged_out: 'Logged out',
    error: 'Connection error',
  };

  const dot = $('#waDot');
  dot.className = `status-dot ${s.state}`;
  $('#waSidebarLabel').textContent = s.state === 'connected' ? (s.user?.name || 'WhatsApp Linked') : (state.mode === 'demo' ? 'Demo Workspace' : 'WA Disconnected');
  $('#waSidebarSub').textContent = s.state === 'connected' ? (s.user?.phone || 'Live sync active') : (s.state === 'qr_ready' ? 'QR ready — scan now' : 'Click to link WhatsApp Web QR');

  const badge = $('#connBadge');
  badge.className = `conn-badge ${s.state}`;
  badge.textContent = labelMap[s.state] || s.state;

  const isConnected = s.state === 'connected';
  const showQr = s.state === 'qr_ready' && s.qrDataUrl;

  $('#qrPlaceholder').classList.toggle('hidden', isConnected || showQr);
  $('#qrImage').classList.toggle('hidden', !showQr);
  $('#qrConnectedCard').classList.toggle('hidden', !isConnected);

  if (showQr) $('#qrImage').src = s.qrDataUrl;
  if (isConnected) {
    $('#connUserName').textContent = s.user?.name || 'WhatsApp Connected';
    $('#connUserPhone').textContent = s.user?.phone || '';
    $('#syncedChatsNum').textContent = s.syncedChats || 0;
    $('#syncedMsgsNum').textContent = s.syncedMessages || 0;
  }

  const errBanner = $('#waErrorBanner');
  errBanner.textContent = s.lastError || '';
  errBanner.classList.toggle('hidden', !s.lastError);

  $('#waConnectBtn').classList.toggle('hidden', isConnected || s.state === 'connecting');
  $('#waDisconnectBtn').classList.toggle('hidden', !(isConnected || s.state === 'qr_ready' || s.state === 'reconnecting'));
  $('#waLogoutBtn').classList.toggle('hidden', !(isConnected || s.hasSavedSession));

  renderModeUi();
}

// Event Listeners
$$('.nav-item').forEach((btn) => btn.addEventListener('click', () => switchView(btn.dataset.view)));
$('#openSidebarBtn').addEventListener('click', () => $('#sidebar').classList.add('open'));
$('#closeSidebarBtn').addEventListener('click', () => $('#sidebar').classList.remove('open'));
$('#sidebarSessionCard').addEventListener('click', () => switchView('connect'));
$('#openInboxFromDash').addEventListener('click', () => switchView('inbox'));

$('#modeDemoBtn').addEventListener('click', async () => {
  await api('/api/mode', { method: 'POST', body: JSON.stringify({ mode: 'demo' }) });
  state.mode = 'demo';
  state.activeChatId = null;
  state.activeChat = null;
  renderModeUi();
  await Promise.all([refreshAnalytics(), refreshConversations()]);
  renderThread();
  renderDrawer();
  toast('Switched to Demo Workspace');
});

$('#modeLiveBtn').addEventListener('click', async () => {
  await api('/api/mode', { method: 'POST', body: JSON.stringify({ mode: 'live' }) });
  state.mode = 'live';
  state.activeChatId = null;
  state.activeChat = null;
  renderModeUi();
  await Promise.all([refreshAnalytics(), refreshConversations()]);
  renderThread();
  renderDrawer();
  if (state.waStatus.state !== 'connected') {
    toast('Switched to Live WA — scan QR under WhatsApp Login');
  }
});

$('#rangeControl').querySelectorAll('button').forEach((btn) => {
  btn.addEventListener('click', () => {
    $('#rangeControl').querySelectorAll('button').forEach((b) => b.classList.remove('active'));
    btn.classList.add('active');
    state.range = Number(btn.dataset.range);
    refreshAnalytics();
  });
});

$('#exportCsvBtn').addEventListener('click', () => {
  window.open(`/api/export/analytics.csv?mode=${state.mode}&range=${state.range}&token=${encodeURIComponent(state.token)}`, '_blank');
});

// Inbox Controls
let searchTimer;
$('#chatSearchInput').addEventListener('input', (e) => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => {
    state.filters.q = e.target.value;
    refreshConversations();
  }, 180);
});

$('#inboxBucketChips').querySelectorAll('button').forEach((btn) => {
  btn.addEventListener('click', () => {
    $('#inboxBucketChips').querySelectorAll('button').forEach((b) => b.classList.remove('active'));
    btn.classList.add('active');
    state.filters.bucket = btn.dataset.bucket;
    refreshConversations();
  });
});

$('#inboxStageFilter').addEventListener('change', (e) => {
  state.filters.stage = e.target.value;
  refreshConversations();
});
$('#inboxTagFilter').addEventListener('change', (e) => {
  state.filters.tag = e.target.value;
  refreshConversations();
});

$('#backToListBtn').addEventListener('click', () => $('#inboxLayout').classList.remove('chat-open'));
$('#toggleDetailsBtn').addEventListener('click', () => {
  state.drawerOpen = !state.drawerOpen;
  renderDrawer();
});
$('#closeDrawerBtn').addEventListener('click', () => {
  state.drawerOpen = false;
  renderDrawer();
});

$('#toggleStarBtn').addEventListener('click', async () => {
  if (!state.activeChat) return;
  state.activeChat = await api(`/api/conversations/${encodeURIComponent(state.activeChat.id)}`, {
    method: 'PATCH',
    body: JSON.stringify({ mode: state.mode, starred: !state.activeChat.starred }),
  });
  renderThread();
  refreshConversations();
});

$('#quickTemplateSelect').addEventListener('change', (e) => {
  const tpl = state.templates.find((t) => t.id === e.target.value);
  if (!tpl || !state.activeChat) return;
  $('#composerInput').value = renderTemplateText(tpl.body, state.activeChat);
  e.target.value = '';
  $('#composerInput').focus();
});

$('#sendMsgBtn').addEventListener('click', sendCurrentMessage);
$('#composerInput').addEventListener('keydown', (e) => {
  if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
    e.preventDefault();
    sendCurrentMessage();
  }
});

// Pipeline View Toggle
$('#pipelineViewToggle').querySelectorAll('button').forEach((btn) => {
  btn.addEventListener('click', () => {
    $('#pipelineViewToggle').querySelectorAll('button').forEach((b) => b.classList.remove('active'));
    btn.classList.add('active');
    state.pipelineView = btn.dataset.pview;
    renderPipeline();
  });
});

// Sharing Composer Events
$('#cmpTemplateSelect').addEventListener('change', (e) => {
  const tpl = state.templates.find((t) => t.id === e.target.value);
  if (tpl) $('#cmpBody').value = tpl.body;
  updateSharePreview();
});
$('#cmpBody').addEventListener('input', updateSharePreview);
$('#cmpShareLink').addEventListener('input', updateSharePreview);

$$('.var-chips button').forEach((btn) => {
  btn.addEventListener('click', () => {
    const area = $('#cmpBody');
    const token = btn.dataset.var;
    const start = area.selectionStart || area.value.length;
    area.value = area.value.slice(0, start) + token + area.value.slice(area.selectionEnd || start);
    area.focus();
    updateSharePreview();
  });
});

$('#segmentPresetSelect').addEventListener('change', (e) => {
  const v = e.target.value;
  if (!v) return;
  state.selectedRecipients.clear();
  if (v === 'all') {
    state.allConversations.forEach((c) => state.selectedRecipients.add(c.id));
  } else if (v.startsWith('stage:')) {
    const st = v.split(':')[1];
    state.allConversations.filter((c) => c.stage === st).forEach((c) => state.selectedRecipients.add(c.id));
  } else if (v.startsWith('tag:')) {
    const tg = v.split(':')[1];
    state.allConversations.filter((c) => (c.tags || []).includes(tg)).forEach((c) => state.selectedRecipients.add(c.id));
  }
  renderRecipientGrid();
  updateSharePreview();
  e.target.value = '';
});

$('#runShareBtn').addEventListener('click', async () => {
  const recipientIds = Array.from(state.selectedRecipients);
  if (!recipientIds.length) return toast('Select at least one recipient first', true);
  const tplId = $('#cmpTemplateSelect').value || null;
  const tpl = state.templates.find((t) => t.id === tplId);
  const btn = $('#runShareBtn');
  btn.disabled = true;
  try {
    const res = await api('/api/campaigns/send', {
      method: 'POST',
      body: JSON.stringify({
        mode: state.mode,
        name: $('#cmpName').value.trim() || 'Quick Share',
        method: $('#cmpMethod').value,
        templateId: tplId,
        templateName: tpl?.name || 'Custom Message',
        body: $('#cmpBody').value.trim(),
        shareLink: $('#cmpShareLink').value.trim(),
        recipientIds,
      }),
    });

    const wrap = $('#shareResultsWrap');
    wrap.classList.remove('hidden');
    wrap.innerHTML = `<div style="font-weight:700;font-size:13px;margin-bottom:4px">Done: ${res.campaign.sentCount} / ${res.campaign.totalRecipients} ready (${res.campaign.method === 'wa_link' ? 'wa.me links' : 'dispatched'})</div>` +
      res.results.map((r) => `
        <div class="result-row">
          <div><strong>${esc(r.name || r.chatId)}</strong> <span style="color:var(--muted);font-family:var(--font-mono);font-size:11.5px">${esc(r.phone || '')}</span></div>
          ${r.ok
            ? `<a class="btn btn-ghost btn-sm" href="${esc(r.waLink)}" target="_blank" rel="noopener noreferrer">Open WhatsApp &rarr;</a>`
            : `<span style="color:var(--danger)">${esc(r.error || 'Failed')}</span>`}
        </div>
      `).join('');

    toast(`Share campaign recorded (${res.campaign.sentCount} ready)`);
    refreshTemplatesAndCampaigns();
    refreshConversations();
  } catch (err) {
    toast(err.message, true);
  } finally {
    btn.disabled = false;
  }
});

// WhatsApp Web Connect Buttons
$('#waConnectBtn').addEventListener('click', async () => {
  try {
    state.waStatus = await api('/api/wa/connect', { method: 'POST' });
    renderWaStatus();
    toast('Starting WhatsApp Web QR session…');
  } catch (err) {
    toast(err.message, true);
  }
});
$('#waDisconnectBtn').addEventListener('click', async () => {
  state.waStatus = await api('/api/wa/disconnect', { method: 'POST' });
  renderWaStatus();
  toast('Disconnected');
});
$('#waLogoutBtn').addEventListener('click', async () => {
  state.waStatus = await api('/api/wa/logout', { method: 'POST' });
  renderWaStatus();
  toast('Session cleared');
});

// Settings & Reset Demo
$('#saveSettingsBtn').addEventListener('click', async () => {
  state.settings = await api('/api/settings', {
    method: 'PATCH',
    body: JSON.stringify({
      defaultShareLink: $('#settingShareLink').value.trim(),
      safeDelayMs: Number($('#settingDelayMs').value || 2500),
    }),
  });
  $('#cmpShareLink').value = state.settings.defaultShareLink || '';
  toast('Settings saved');
});

$('#resetDemoBtn').addEventListener('click', async () => {
  await api('/api/demo/reset', { method: 'POST' });
  await bootstrap();
  toast('Demo data restored');
});

// Modals
$('#newChatBtn').addEventListener('click', () => $('#newContactModal').classList.remove('hidden'));
$('#newTemplateBtn').addEventListener('click', () => openTemplateModal());
$$('[data-close]').forEach((btn) => {
  btn.addEventListener('click', () => $(`#${btn.dataset.close}`).classList.add('hidden'));
});

$('#newContactForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  const tags = String(fd.get('tags') || '').split(',').map((s) => s.trim()).filter(Boolean);
  try {
    const created = await api('/api/conversations', {
      method: 'POST',
      body: JSON.stringify({
        mode: state.mode,
        phone: fd.get('phone'),
        name: fd.get('name'),
        company: fd.get('company'),
        stage: fd.get('stage'),
        dealValue: Number(fd.get('dealValue') || 0),
        tags,
      }),
    });
    e.target.reset();
    $('#newContactModal').classList.add('hidden');
    await refreshConversations();
    await openConversation(created.id);
    toast('Contact added');
  } catch (err) {
    toast(err.message, true);
  }
});

$('#templateForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  try {
    await api('/api/templates', {
      method: 'POST',
      body: JSON.stringify({
        id: fd.get('id') || undefined,
        name: fd.get('name'),
        category: fd.get('category'),
        body: fd.get('body'),
      }),
    });
    $('#templateModal').classList.add('hidden');
    await refreshTemplatesAndCampaigns();
    toast('Template saved');
  } catch (err) {
    toast(err.message, true);
  }
});

// Auto-Replies UI
const MATCH_LABELS = {
  contains: 'Contains',
  exact: 'Exact',
  starts_with: 'Starts with',
  any: 'Any message',
};

async function refreshAutoReplies() {
  const res = await api('/api/auto-replies');
  state.autoReplies = res.items || [];
  state.settings.autoReplyEnabled = Boolean(res.enabled);
  state.settings.autoReplyDelayMs = Number(res.delayMs ?? 1200);
  renderAutoReplies();
}

function renderAutoReplies() {
  const listEl = $('#autoReplyList');
  if (!listEl) return;

  const masterOn = state.settings.autoReplyEnabled !== false;
  $('#autoReplyMasterToggle').checked = masterOn;
  $('#autoReplyMasterLabel').textContent = masterOn ? 'ON' : 'OFF';
  $('#arDelayInput').value = state.settings.autoReplyDelayMs ?? 1200;

  if (!state.autoReplies.length) {
    listEl.innerHTML = `<div class="empty-state" style="padding:24px"><h3>No auto-replies yet</h3><p>Click <strong>+ Add Reply</strong> to automatically reply when a matching message arrives on WhatsApp.</p></div>`;
    return;
  }

  listEl.innerHTML = state.autoReplies.map((r) => `
    <div class="ar-card${r.enabled ? '' : ' disabled'}">
      <div class="ar-head">
        <div class="ar-title-row">
          <span class="ar-name">${esc(r.name || 'Custom Reply')}</span>
          <span class="ar-match-pill">${esc(MATCH_LABELS[r.matchType] || r.matchType)}${r.matchType === 'any' ? '' : `: ${esc(r.keyword)}`}</span>
        </div>
        <label class="toggle-wrap" title="Toggle this rule">
          <input type="checkbox" data-toggle-ar="${esc(r.id)}"${r.enabled ? ' checked' : ''} />
          <span class="toggle-slider"></span>
        </label>
      </div>
      <div class="ar-reply">${esc(r.reply)}</div>
      <div class="ar-foot">
        <span>${r.hitCount || 0} sent · Cooldown ${r.cooldownMin ?? 15}m${r.skipGroups !== false ? ' · Skips groups' : ''}</span>
        <div class="tpl-actions">
          <button class="btn btn-ghost btn-sm" data-edit-ar="${esc(r.id)}">Edit</button>
          <button class="btn btn-ghost btn-sm" style="color:var(--danger)" data-del-ar="${esc(r.id)}">Delete</button>
        </div>
      </div>
    </div>
  `).join('');

  listEl.querySelectorAll('[data-toggle-ar]').forEach((cb) => {
    cb.addEventListener('change', async () => {
      try {
        await api(`/api/auto-replies/${encodeURIComponent(cb.dataset.toggleAr)}`, {
          method: 'PATCH',
          body: JSON.stringify({ enabled: cb.checked }),
        });
        await refreshAutoReplies();
        toast(cb.checked ? 'Auto-reply enabled' : 'Auto-reply paused');
      } catch (err) {
        toast(err.message, true);
      }
    });
  });

  listEl.querySelectorAll('[data-edit-ar]').forEach((btn) => {
    btn.addEventListener('click', () => openAutoReplyModal(state.autoReplies.find((r) => r.id === btn.dataset.editAr)));
  });

  listEl.querySelectorAll('[data-del-ar]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await api(`/api/auto-replies/${encodeURIComponent(btn.dataset.delAr)}`, { method: 'DELETE' });
        await refreshAutoReplies();
        toast('Auto-reply deleted');
      } catch (err) {
        toast(err.message, true);
      }
    });
  });
}

function syncArKeywordVisibility() {
  const isAny = $('#arMatchTypeSelect').value === 'any';
  $('#arKeywordField').classList.toggle('hidden', isAny);
}

function openAutoReplyModal(rule = null) {
  const form = $('#autoReplyForm');
  form.reset();
  form.id.value = rule?.id || '';
  form.name.value = rule?.name || '';
  form.matchType.value = rule?.matchType || 'contains';
  form.keyword.value = rule?.keyword || '';
  form.reply.value = rule?.reply || '';
  form.cooldownMin.value = rule?.cooldownMin ?? 15;
  form.skipGroups.checked = rule ? rule.skipGroups !== false : true;
  $('#arModalTitle').textContent = rule ? 'Edit Custom Auto-Reply' : 'Add Custom Auto-Reply';
  syncArKeywordVisibility();
  $('#autoReplyModal').classList.remove('hidden');
}

$('#addAutoReplyBtn').addEventListener('click', () => openAutoReplyModal());
$('#arMatchTypeSelect').addEventListener('change', syncArKeywordVisibility);

$('#autoReplyMasterToggle').addEventListener('change', async (e) => {
  try {
    state.settings = await api('/api/settings', {
      method: 'PATCH',
      body: JSON.stringify({ autoReplyEnabled: e.target.checked }),
    });
    $('#autoReplyMasterLabel').textContent = e.target.checked ? 'ON' : 'OFF';
    toast(e.target.checked ? 'Auto-replies turned ON' : 'Auto-replies paused');
  } catch (err) {
    toast(err.message, true);
  }
});

$('#saveArSettingsBtn').addEventListener('click', async () => {
  try {
    state.settings = await api('/api/settings', {
      method: 'PATCH',
      body: JSON.stringify({ autoReplyDelayMs: Number($('#arDelayInput').value || 0) }),
    });
    toast('Typing delay saved');
  } catch (err) {
    toast(err.message, true);
  }
});

$('#autoReplyForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  try {
    await api('/api/auto-replies', {
      method: 'POST',
      body: JSON.stringify({
        id: fd.get('id') || undefined,
        name: fd.get('name'),
        matchType: fd.get('matchType'),
        keyword: fd.get('keyword'),
        reply: fd.get('reply'),
        cooldownMin: Number(fd.get('cooldownMin') || 0),
        skipGroups: e.target.skipGroups.checked,
      }),
    });
    $('#autoReplyModal').classList.add('hidden');
    await refreshAutoReplies();
    toast('Custom auto-reply saved');
  } catch (err) {
    toast(err.message, true);
  }
});

async function runArTest(simulate = false) {
  const text = $('#arTestInput').value.trim();
  if (!text) return toast('Enter a test message first', true);
  const firstChatId = state.allConversations[0]?.id || null;
  try {
    const res = await api('/api/auto-replies/test', {
      method: 'POST',
      body: JSON.stringify({ text, simulate, chatId: firstChatId }),
    });
    const box = $('#arTestResult');
    box.classList.remove('hidden');
    if (!res.matched) {
      box.innerHTML = '<div class="preview-label">No rule matched</div><div style="font-size:12.5px;color:var(--muted)">No enabled auto-reply matched this message (or Auto-Replies is turned OFF).</div>';
    } else {
      box.innerHTML = `<div class="preview-label">Matched: ${esc(res.matched.name)} (${esc(MATCH_LABELS[res.matched.matchType] || res.matched.matchType)})</div><div class="preview-text">${esc(res.replyText)}</div>`;
      if (res.simulated) {
        await refreshAutoReplies();
        await refreshConversations();
        toast(`Auto-reply simulated in ${state.allConversations[0]?.name || 'chat'}`);
      }
    }
  } catch (err) {
    toast(err.message, true);
  }
}

$('#arTestBtn').addEventListener('click', () => runArTest(false));
$('#arSimulateBtn').addEventListener('click', () => runArTest(true));

// Real-Time Socket.IO Hooks
socket.on('wa:status', (status) => {
  state.waStatus = status;
  renderWaStatus();
});

socket.on('wa:message', (payload) => {
  if (payload.mode !== state.mode) return;
  if (state.activeChat && payload.chat?.id === state.activeChat.id) {
    if (!state.activeChat.messages.some((m) => m.id === payload.message.id)) {
      state.activeChat.messages.push(payload.message);
      renderThread();
    }
  }
  refreshConversations();
  if (state.view === 'dashboard') refreshAnalytics();
});

socket.on('crm:auto_replies_updated', ({ items }) => {
  if (Array.isArray(items)) {
    state.autoReplies = items;
    if (state.view === 'autoreplies') renderAutoReplies();
  }
});

socket.on('crm:auto_reply', ({ rule, replyText }) => {
  if (rule) {
    toast(`Auto-replied (${rule.name}): ${String(replyText || '').slice(0, 40)}…`);
    refreshAutoReplies();
  }
});

socket.on('crm:refresh', () => {
  refreshConversations();
  if (state.view === 'dashboard') refreshAnalytics();
});

socket.on('crm:mode', ({ mode }) => {
  if (mode !== state.mode) {
    state.mode = mode;
    renderModeUi();
    refreshConversations();
    refreshAnalytics();
  }
});

// Auth & Developer Login Windows
$('#tabUserLogin').addEventListener('click', () => switchAuthTab('user'));
$('#tabDevLogin').addEventListener('click', () => switchAuthTab('dev'));

$('#userLoginForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const errEl = $('#userLoginError');
  errEl.classList.add('hidden');
  try {
    const res = await api('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({
        username: $('#loginUsername').value.trim(),
        password: $('#loginPassword').value,
      }),
    });
    setToken(res.token);
    $('#loginPassword').value = '';
    await bootstrap();
    switchView('dashboard');
    toast(`Welcome back, ${res.user.displayName}`);
  } catch (err) {
    errEl.textContent = err.message;
    errEl.classList.remove('hidden');
  }
});

$('#devLoginForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const errEl = $('#devLoginError');
  errEl.classList.add('hidden');
  try {
    const res = await api('/api/auth/dev-login', {
      method: 'POST',
      body: JSON.stringify({
        username: $('#devUsername').value.trim(),
        password: $('#devPassword').value,
      }),
    });
    setToken(res.token);
    $('#devPassword').value = '';
    await bootstrap();
    switchView('dev');
    toast(`Developer signed in as @${res.user.username}`);
  } catch (err) {
    errEl.textContent = err.message;
    errEl.classList.remove('hidden');
  }
});

$('#logoutBtn').addEventListener('click', async () => {
  try {
    await api('/api/auth/logout', { method: 'POST' });
  } catch {
    // ignore logout errors
  }
  setToken('');
  state.user = null;
  state.impersonatedBy = null;
  state.activeChatId = null;
  state.activeChat = null;
  state.devUsers = [];
  state.devTeams = [];
  state.teams = [];
  state.teamDirectory = [];
  state.devAudit = [];
  tuitionData = null;
  showAuthOverlay('user');
  toast('Signed out');
});

$('#returnDevBtn').addEventListener('click', async () => {
  try {
    const res = await api('/api/auth/return-dev', { method: 'POST' });
    setToken(res.token);
    await bootstrap();
    switchView('dev');
    toast('Returned to Developer account');
  } catch (err) {
    toast(err.message, true);
  }
});

// Developer & Team Workspace State
let devSubTab = 'accounts';
let devRoleFilter = 'all';
let devSearchTerm = '';

function roleBadgeHtml(role) {
  if (role === 'dev') return '<span class="role-badge dev">DEV</span>';
  if (role === 'admin') return '<span class="role-badge admin">ADMIN</span>';
  return '<span class="role-badge">USER</span>';
}

function teamNameById(teamId) {
  const list = state.devTeams || state.teams || [];
  return list.find((t) => t.id === teamId)?.name || 'Unassigned';
}

// Developer Console
async function refreshDevConsole() {
  if (state.user?.role !== 'dev') return;
  try {
    const res = await api('/api/dev/users');
    state.devUsers = res.items || [];
    state.devTeams = res.teams || [];
    state.teams = res.teams || [];
    state.teamCollabEnabled = res.teamCollabEnabled !== false;
    state.devActiveSessions = res.activeSessions || 0;
    state.devAudit = res.auditLog || [];
    renderDevConsole();
  } catch (err) {
    toast(err.message, true);
  }
}

async function refreshTeamsView() {
  if (state.user?.role !== 'dev' && state.user?.role !== 'admin') return;
  try {
    const res = await api('/api/teams');
    state.teams = res.items || [];
    state.teamDirectory = res.directory || [];
    state.teamCollabEnabled = res.teamCollabEnabled !== false;
    const sub = $('#teamCollabSub');
    if (sub) {
      sub.textContent = state.teamCollabEnabled
        ? 'Admin Team Mode is ON — co-admins in the same team share inbox conversations, students, and handoff notes.'
        : 'Admin Team Mode is currently paused by a Developer.';
    }
    const container = $('#teamsWorkspaceContainer');
    if (container) {
      renderTeamsGrid(container, state.teams, state.teamDirectory, {
        isDev: state.user?.role === 'dev',
        onChanged: async () => { await refreshTeamsView(); },
      });
    }
  } catch (err) {
    toast(err.message, true);
  }
}

function syncDevSubTabUi() {
  $$('#devSubTabs button').forEach((b) => b.classList.toggle('active', b.dataset.devtab === devSubTab));
  ['accounts', 'teams', 'audit'].forEach((t) => {
    const el = $(`#devTab-${t}`);
    if (el) el.classList.toggle('hidden', t !== devSubTab);
  });
}

function renderDevConsole() {
  syncDevSubTabUi();
  const users = state.devUsers || [];
  const teams = state.devTeams || [];
  const activeCount = users.filter((u) => u.active).length;
  const adminCount = users.filter((u) => u.role === 'admin').length;
  const devCount = users.filter((u) => u.role === 'dev').length;
  const collabToggle = $('#globalCollabToggle');
  if (collabToggle) collabToggle.checked = state.teamCollabEnabled !== false;

  $('#devKpiGrid').innerHTML = `
    <div class="kpi-card">
      <div class="kpi-label">Total Accounts</div>
      <div class="kpi-value">${users.length}</div>
      <div class="kpi-meta">${activeCount} active</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Admins</div>
      <div class="kpi-value">${adminCount}</div>
      <div class="kpi-meta">Can lead &amp; work in teams</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Teams</div>
      <div class="kpi-value">${teams.length}</div>
      <div class="kpi-meta">${state.teamCollabEnabled !== false ? 'Collaboration ON' : 'Collaboration OFF'}</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Active Sessions</div>
      <div class="kpi-value">${state.devActiveSessions || 0}</div>
      <div class="kpi-meta">${devCount} developer${devCount === 1 ? '' : 's'}</div>
    </div>
  `;

  const permLabels = [
    ['canManageAutoReplies', 'Auto-Replies'],
    ['canBroadcast', 'Share'],
    ['canExport', 'Exports'],
    ['canConnectWA', 'WA QR'],
  ];

  const q = devSearchTerm.trim().toLowerCase();
  const filtered = users.filter((u) => {
    if (devRoleFilter !== 'all' && u.role !== devRoleFilter) return false;
    if (q && !(`${u.displayName} ${u.username} ${u.address || ''} ${u.notes || ''}`.toLowerCase().includes(q))) return false;
    return true;
  });

  $('#devUsersList').innerHTML = filtered.length ? filtered.map((u) => {
    const isSelf = u.id === state.user?.id;
    const isDev = u.role === 'dev';
    const isAdmin = u.role === 'admin';
    const permsHtml = permLabels.map(([k, lbl]) => {
      const on = isDev || isAdmin || u.permissions?.[k] !== false;
      return `<span class="perm-pill${on ? '' : ' off'}">${lbl}</span>`;
    }).join('');
    const promoBtn = !isDev
      ? (isAdmin
          ? `<button class="btn btn-ghost btn-sm" data-dev-role="${esc(u.id)}" data-target-role="user">Remove Admin</button>`
          : `<button class="btn btn-admin-promote btn-sm" data-dev-role="${esc(u.id)}" data-target-role="admin">Make Admin</button>`)
      : '';
    return `
      <div class="ar-card${u.active ? '' : ' disabled'}">
        <div class="ar-head">
          <div class="ar-title-row">
            <span class="ar-name">${esc(u.displayName)}</span>
            ${roleBadgeHtml(u.role)}
            ${u.active ? '' : '<span class="role-badge suspended">SUSPENDED</span>'}
            <span class="perm-pill off" style="opacity:1">@${esc(u.username)}</span>
            <span style="font-size:12.5px;color:var(--muted)">Team: <strong>${esc(teamNameById(u.teamId))}</strong></span>
            ${u.hasSignature ? '<span class="class-fee-badge">Signature</span>' : ''}
          </div>
          <label class="toggle-wrap" title="Activate / Suspend account">
            <input type="checkbox" data-dev-active="${esc(u.id)}"${u.active ? ' checked' : ''}${isSelf ? ' disabled' : ''} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        ${u.address ? `<div style="font-size:13px;color:var(--ink-2)">Address: ${esc(u.address)}</div>` : ''}
        ${u.notes ? `<div style="font-size:12.5px;color:var(--muted)">${esc(u.notes)}</div>` : ''}
        <div class="perm-pills">${permsHtml}</div>
        <div class="ar-foot">
          <span>Last login: ${u.lastLoginAt ? relTime(u.lastLoginAt) : 'never'}</span>
          <div class="tpl-actions" style="flex-wrap:wrap">
            ${promoBtn}
            ${!isSelf && u.active ? `<button class="btn btn-ghost btn-sm" data-dev-impersonate="${esc(u.id)}">Inspect</button>` : ''}
            <button class="btn btn-ghost btn-sm" data-dev-edit="${esc(u.id)}">Edit</button>
            ${!isSelf ? `<button class="btn btn-ghost btn-sm" style="color:var(--danger)" data-dev-del="${esc(u.id)}">Delete</button>` : ''}
          </div>
        </div>
      </div>
    `;
  }).join('') : '<span class="panel-sub">No accounts match your filter.</span>';

  // Wire role promote / demote buttons
  $('#devUsersList').querySelectorAll('[data-dev-role]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const targetRole = btn.dataset.targetRole;
      const target = users.find((u) => u.id === btn.dataset.devRole);
      if (!target) return;
      try {
        await api(`/api/dev/users/${encodeURIComponent(target.id)}/role`, {
          method: 'POST',
          body: JSON.stringify({ role: targetRole }),
        });
        await refreshDevConsole();
        toast(targetRole === 'admin' ? `${target.displayName} promoted to Admin` : `${target.displayName} set to Teacher/User`);
      } catch (err) {
        toast(err.message, true);
      }
    });
  });

  $('#devUsersList').querySelectorAll('[data-dev-active]').forEach((cb) => {
    cb.addEventListener('change', async () => {
      try {
        await api(`/api/dev/users/${encodeURIComponent(cb.dataset.devActive)}`, {
          method: 'PATCH',
          body: JSON.stringify({ active: cb.checked }),
        });
        await refreshDevConsole();
        toast(cb.checked ? 'Account activated' : 'Account suspended');
      } catch (err) {
        cb.checked = !cb.checked;
        toast(err.message, true);
      }
    });
  });

  $('#devUsersList').querySelectorAll('[data-dev-edit]').forEach((btn) => {
    btn.addEventListener('click', () => openAccountModal(users.find((u) => u.id === btn.dataset.devEdit)));
  });

  $('#devUsersList').querySelectorAll('[data-dev-impersonate]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        const res = await api(`/api/dev/users/${encodeURIComponent(btn.dataset.devImpersonate)}/impersonate`, { method: 'POST' });
        setToken(res.token);
        await bootstrap();
        switchView('dashboard');
        toast(`Opened workspace as @${res.user.username}`);
      } catch (err) {
        toast(err.message, true);
      }
    });
  });

  $('#devUsersList').querySelectorAll('[data-dev-del]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const target = users.find((u) => u.id === btn.dataset.devDel);
      if (!target || !confirm(`Delete account "@${target.username}"?`)) return;
      try {
        await api(`/api/dev/users/${encodeURIComponent(target.id)}`, { method: 'DELETE' });
        await refreshDevConsole();
        toast(`Deleted @${target.username}`);
      } catch (err) {
        toast(err.message, true);
      }
    });
  });

  const devTeamsEl = $('#devTeamsContainer');
  if (devTeamsEl) {
    renderTeamsGrid(devTeamsEl, teams, users, {
      isDev: true,
      onChanged: async () => { await refreshDevConsole(); },
    });
  }

  $('#devAuditList').innerHTML = state.devAudit.length
    ? state.devAudit.map((entry) => `
      <div class="cmp-card">
        <div class="tpl-top">
          <span class="tpl-name">@${esc(entry.actor)}</span>
          <span class="tpl-cat">${esc(entry.action)} · ${relTime(entry.createdAt)}</span>
        </div>
        <div class="cmp-stats">${esc(entry.detail)}</div>
      </div>
    `).join('')
    : '<span class="panel-sub">No activity recorded yet.</span>';
}

function renderTeamsGrid(container, teams, directory, { isDev = false, onChanged }) {
  if (!teams.length) {
    container.innerHTML = '<div class="panel-sub">No teams yet. Click "+ New Team" to create one.</div>';
    return;
  }

  container.innerHTML = teams.map((t) => {
    const memberIds = new Set((t.members || []).map((m) => m.id));
    const available = (directory || []).filter((u) => !memberIds.has(u.id) && (isDev || u.role !== 'dev'));
    const membersHtml = (t.members || []).length
      ? t.members.map((m) => `
          <span class="member-pill">
            ${roleBadgeHtml(m.role)}
            <span>${esc(m.displayName)}</span>
            ${(isDev || m.role !== 'dev') ? `<button type="button" title="Remove from team" data-rm-team="${esc(t.id)}" data-rm-user="${esc(m.id)}">&times;</button>` : ''}
          </span>
        `).join('')
      : '<span class="panel-sub">No members assigned yet.</span>';

    const notesHtml = (t.notes || []).length
      ? t.notes.map((n) => `
          <div class="team-note-item${n.pinned ? ' pinned' : ''}${n.resolved ? ' resolved' : ''}">
            <div class="team-note-meta">
              <span><strong>${esc(n.author)}</strong> · ${roleBadgeHtml(n.authorRole)} · ${relTime(n.createdAt)}</span>
              <span class="team-note-actions">
                <button type="button" data-pin-team="${esc(t.id)}" data-pin-note="${esc(n.id)}" data-pinned="${n.pinned ? '1' : '0'}">${n.pinned ? 'Unpin' : 'Pin'}</button>
                <button type="button" data-res-team="${esc(t.id)}" data-res-note="${esc(n.id)}" data-resolved="${n.resolved ? '1' : '0'}">${n.resolved ? 'Reopen' : 'Done'}</button>
                <button type="button" data-del-team="${esc(t.id)}" data-del-note="${esc(n.id)}">Del</button>
              </span>
            </div>
            <div>${esc(n.text)}</div>
          </div>
        `).join('')
      : '<span class="panel-sub" style="font-size:12px">No team handoff notes yet. Post one below to coordinate with co-admins.</span>';

    return `
      <div class="team-card">
        <div class="team-card-head">
          <div>
            <div class="team-title">${esc(t.name)}</div>
            <div class="team-branch">${esc(t.branch || 'Shared Workspace')} · ${t.memberCount || 0} members (${t.adminsCount || 0} admin/dev)</div>
          </div>
          <div class="tpl-actions">
            <button type="button" class="btn btn-ghost btn-sm" data-edit-team="${esc(t.id)}">Edit</button>
            ${isDev && teams.length > 1 ? `<button type="button" class="btn btn-ghost btn-sm" style="color:var(--danger)" data-delete-team="${esc(t.id)}">Delete</button>` : ''}
          </div>
        </div>
        ${t.description ? `<div style="font-size:12.5px;color:var(--ink-2)">${esc(t.description)}</div>` : ''}
        <div class="team-toggles">
          <span class="perm-pill${t.collabMode ? '' : ' off'}">Team Mode: ${t.collabMode ? 'ON' : 'OFF'}</span>
          <span class="perm-pill${t.sharedInbox ? '' : ' off'}">Shared Inbox</span>
          <span class="perm-pill${t.sharedStudents ? '' : ' off'}">Shared Students</span>
        </div>
        <div>
          <div style="font-size:11.5px;font-weight:700;color:var(--muted);margin-bottom:7px;text-transform:uppercase;letter-spacing:0.05em">Team Members</div>
          <div class="team-member-list">${membersHtml}</div>
          ${available.length ? `
            <div class="team-add-row" style="margin-top:9px">
              <select data-add-member-select="${esc(t.id)}">
                ${available.map((u) => `<option value="${esc(u.id)}">${esc(u.displayName)} (@${esc(u.username)} · ${u.role.toUpperCase()})</option>`).join('')}
              </select>
              <button type="button" class="btn btn-ghost btn-sm" data-add-member-btn="${esc(t.id)}">+ Add</button>
            </div>
          ` : ''}
        </div>
        <div class="team-notes-box">
          <div style="font-size:11.5px;font-weight:700;color:var(--muted);text-transform:uppercase;letter-spacing:0.05em">Admin Handoff Notes</div>
          <form class="team-note-form" data-note-form="${esc(t.id)}">
            <input type="text" name="text" placeholder="Write a note for co-admins in this team..." required />
            <button type="submit" class="btn btn-primary btn-sm">Post</button>
          </form>
          ${notesHtml}
        </div>
      </div>
    `;
  }).join('');

  container.querySelectorAll('[data-edit-team]').forEach((btn) => {
    btn.addEventListener('click', () => openTeamModal(teams.find((t) => t.id === btn.dataset.editTeam)));
  });

  container.querySelectorAll('[data-delete-team]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const target = teams.find((t) => t.id === btn.dataset.deleteTeam);
      if (!target || !confirm(`Delete team "${target.name}"? Members will be moved to another team.`)) return;
      try {
        await api(`/api/teams/${encodeURIComponent(target.id)}`, { method: 'DELETE' });
        toast(`Deleted "${target.name}"`);
        if (onChanged) await onChanged();
      } catch (err) { toast(err.message, true); }
    });
  });

  container.querySelectorAll('[data-add-member-btn]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const tid = btn.dataset.addMemberBtn;
      const sel = container.querySelector(`[data-add-member-select="${CSS.escape(tid)}"]`);
      if (!sel?.value) return;
      try {
        await api(`/api/teams/${encodeURIComponent(tid)}/members`, {
          method: 'POST',
          body: JSON.stringify({ userId: sel.value }),
        });
        toast('Member added to team');
        if (onChanged) await onChanged();
      } catch (err) { toast(err.message, true); }
    });
  });

  container.querySelectorAll('[data-rm-team]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await api(`/api/teams/${encodeURIComponent(btn.dataset.rmTeam)}/members/${encodeURIComponent(btn.dataset.rmUser)}`, {
          method: 'DELETE',
        });
        toast('Member removed from team');
        if (onChanged) await onChanged();
      } catch (err) { toast(err.message, true); }
    });
  });

  container.querySelectorAll('[data-note-form]').forEach((form) => {
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const text = form.text.value.trim();
      if (!text) return;
      try {
        await api(`/api/teams/${encodeURIComponent(form.dataset.noteForm)}/notes`, {
          method: 'POST',
          body: JSON.stringify({ text }),
        });
        form.reset();
        toast('Team note posted');
        if (onChanged) await onChanged();
      } catch (err) { toast(err.message, true); }
    });
  });

  container.querySelectorAll('[data-pin-team]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await api(`/api/teams/${encodeURIComponent(btn.dataset.pinTeam)}/notes/${encodeURIComponent(btn.dataset.pinNote)}`, {
          method: 'PATCH',
          body: JSON.stringify({ pinned: btn.dataset.pinned !== '1' }),
        });
        if (onChanged) await onChanged();
      } catch (err) { toast(err.message, true); }
    });
  });

  container.querySelectorAll('[data-res-team]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await api(`/api/teams/${encodeURIComponent(btn.dataset.resTeam)}/notes/${encodeURIComponent(btn.dataset.resNote)}`, {
          method: 'PATCH',
          body: JSON.stringify({ resolved: btn.dataset.resolved !== '1' }),
        });
        if (onChanged) await onChanged();
      } catch (err) { toast(err.message, true); }
    });
  });

  container.querySelectorAll('[data-del-team]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await api(`/api/teams/${encodeURIComponent(btn.dataset.delTeam)}/notes/${encodeURIComponent(btn.dataset.delNote)}`, {
          method: 'DELETE',
        });
        if (onChanged) await onChanged();
      } catch (err) { toast(err.message, true); }
    });
  });
}

function openTeamModal(team = null) {
  const form = $('#teamForm');
  form.reset();
  form.id.value = team?.id || '';
  form.name.value = team?.name || '';
  form.branch.value = team?.branch || '';
  form.description.value = team?.description || '';
  form.collabMode.checked = team ? team.collabMode !== false : true;
  form.sharedInbox.checked = team ? team.sharedInbox !== false : true;
  form.sharedStudents.checked = team ? team.sharedStudents !== false : true;
  $('#teamModalTitle').textContent = team ? `Edit ${team.name}` : 'Create Team';
  $('#teamModal').classList.remove('hidden');
}

function syncAccountModalRole() {
  const role = $('#accRoleSelect').value;
  $('#accPermsBox').classList.toggle('hidden', role !== 'user');
}

function openAccountModal(user = null) {
  const form = $('#accountForm');
  form.reset();
  form.id.value = user?.id || '';
  form.username.value = user?.username || '';
  form.username.disabled = false;
  form.role.value = user?.role || 'user';
  form.displayName.value = user?.displayName || '';
  if (form.address) form.address.value = user?.address || '';
  form.notes.value = user?.notes || '';
  form.password.value = '';
  form.password.required = !user;
  $('#accPasswordLabel').textContent = user ? 'New Password (leave blank to keep current)' : 'Password';
  $('#accModalTitle').textContent = user ? `Edit @${user.username}` : 'Add New Account';

  const teams = state.devTeams || state.teams || [];
  $('#accTeamSelect').innerHTML = `<option value="">Unassigned</option>` +
    teams.map((t) => `<option value="${esc(t.id)}"${t.id === user?.teamId ? ' selected' : ''}>${esc(t.name)}</option>`).join('');

  const perms = user?.permissions || {};
  form.canManageAutoReplies.checked = perms.canManageAutoReplies !== false;
  form.canBroadcast.checked = perms.canBroadcast !== false;
  form.canExport.checked = perms.canExport !== false;
  form.canConnectWA.checked = perms.canConnectWA !== false;

  syncAccountModalRole();
  $('#accountModal').classList.remove('hidden');
}

function readSignatureAsPngDataUrl(file) {
  return new Promise((resolve, reject) => {
    const allowed = ['image/png', 'image/jpeg', 'image/webp'];
    if (!allowed.includes(file.type)) {
      return reject(new Error('Please upload a PNG, JPG, or WebP image.'));
    }
    if (file.size > 4 * 1024 * 1024) {
      return reject(new Error('Signature image is too large (max 4 MB source).'));
    }
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('Could not read signature image.'));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error('Invalid image file.'));
      img.onload = () => {
        const maxW = 560;
        const maxH = 200;
        const scale = Math.min(1, maxW / img.width, maxH / img.height);
        const w = Math.max(1, Math.round(img.width * scale));
        const h = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext('2d');
        ctx.drawImage(img, 0, 0, w, h);
        const out = canvas.toDataURL('image/png');
        const approxBytes = Math.ceil(((out.split(',')[1] || '').length * 3) / 4);
        if (approxBytes > 500 * 1024) {
          return reject(new Error('Signature must be under 500 KB after resizing. Try a simpler image.'));
        }
        resolve(out);
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  });
}

$('#myAccSigFile')?.addEventListener('change', async (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  try {
    const dataUrl = await readSignatureAsPngDataUrl(file);
    pendingSignatureDataUrl = dataUrl;
    syncMyAccSigPreview(dataUrl);
    toast('Signature ready — click Save Changes to apply');
  } catch (err) {
    e.target.value = '';
    toast(err.message, true);
  }
});

$('#myAccClearSigBtn')?.addEventListener('click', () => {
  pendingSignatureDataUrl = '';
  const fileEl = $('#myAccSigFile');
  if (fileEl) fileEl.value = '';
  syncMyAccSigPreview('');
  toast('Signature marked for removal — click Save Changes');
});

$('#openMyAccountBtn')?.addEventListener('click', openMyAccountModal);
$('#myAccOpenDevBtn')?.addEventListener('click', () => {
  $('#myAccountModal').classList.add('hidden');
  switchView('dev');
});
$('#myAccLogoutBtn')?.addEventListener('click', () => {
  $('#myAccountModal').classList.add('hidden');
  $('#logoutBtn')?.click();
});
$('#myAccountForm')?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const payload = {
    displayName: $('#myAccDisplayName').value.trim(),
    address: $('#myAccAddress').value.trim(),
  };
  if (pendingSignatureDataUrl !== undefined) {
    payload.signatureDataUrl = pendingSignatureDataUrl;
  }
  const newPassword = $('#myAccNewPw').value;
  if (newPassword) {
    payload.currentPassword = $('#myAccCurrentPw').value;
    payload.newPassword = newPassword;
  }
  try {
    const res = await api('/api/auth/profile', { method: 'POST', body: JSON.stringify(payload) });
    if (res.user) {
      state.user = res.user;
      renderUserUi();
    }
    pendingSignatureDataUrl = undefined;
    $('#myAccountModal').classList.add('hidden');
    toast(newPassword ? 'Profile, signature & password updated' : 'Profile saved');
  } catch (err) {
    toast(err.message, true);
  }
});

$('#addAccountBtn')?.addEventListener('click', () => openAccountModal());
$('#accRoleSelect')?.addEventListener('change', syncAccountModalRole);
$('#createTeamBtn')?.addEventListener('click', () => openTeamModal());
$('#devCreateTeamBtn')?.addEventListener('click', () => openTeamModal());

$$('#devSubTabs button').forEach((btn) => {
  btn.addEventListener('click', () => {
    devSubTab = btn.dataset.devtab;
    syncDevSubTabUi();
  });
});

$$('#devRoleFilters .filter-chip').forEach((chip) => {
  chip.addEventListener('click', () => {
    devRoleFilter = chip.dataset.rfilter;
    $$('#devRoleFilters .filter-chip').forEach((c) => c.classList.toggle('active', c === chip));
    renderDevConsole();
  });
});

$('#devSearchInput')?.addEventListener('input', (e) => {
  devSearchTerm = e.target.value;
  renderDevConsole();
});

$('#globalCollabToggle')?.addEventListener('change', async (e) => {
  try {
    const res = await api('/api/dev/settings', {
      method: 'PATCH',
      body: JSON.stringify({ teamCollabEnabled: e.target.checked }),
    });
    state.teamCollabEnabled = res.teamCollabEnabled;
    toast(`Admin Team Mode ${res.teamCollabEnabled ? 'enabled' : 'paused'}`);
    await refreshDevConsole();
  } catch (err) {
    e.target.checked = !e.target.checked;
    toast(err.message, true);
  }
});

$('#teamForm')?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const form = e.target;
  const id = form.id.value;
  const payload = {
    name: form.name.value.trim(),
    branch: form.branch.value.trim(),
    description: form.description.value.trim(),
    collabMode: form.collabMode.checked,
    sharedInbox: form.sharedInbox.checked,
    sharedStudents: form.sharedStudents.checked,
  };
  try {
    if (id) {
      await api(`/api/teams/${encodeURIComponent(id)}`, { method: 'PATCH', body: JSON.stringify(payload) });
      toast('Team updated');
    } else {
      await api('/api/teams', { method: 'POST', body: JSON.stringify(payload) });
      toast('Team created');
    }
    $('#teamModal').classList.add('hidden');
    if (state.view === 'dev') await refreshDevConsole();
    else await refreshTeamsView();
  } catch (err) {
    toast(err.message, true);
  }
});

$('#accountForm')?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const form = e.target;
  const id = form.id.value;
  const payload = {
    username: form.username.value.trim(),
    displayName: form.displayName.value.trim(),
    address: form.address ? form.address.value.trim() : '',
    role: form.role.value,
    teamId: form.teamId.value,
    notes: form.notes.value.trim(),
    permissions: {
      canManageAutoReplies: form.canManageAutoReplies.checked,
      canBroadcast: form.canBroadcast.checked,
      canExport: form.canExport.checked,
      canConnectWA: form.canConnectWA.checked,
    },
  };
  if (form.password.value) payload.password = form.password.value;

  try {
    if (id) {
      const updated = await api(`/api/dev/users/${encodeURIComponent(id)}`, { method: 'PATCH', body: JSON.stringify(payload) });
      if (updated.newToken) setToken(updated.newToken);
      if (updated.id === state.user?.id) {
        const { newToken: _ignored, ...cleanUser } = updated;
        state.user = cleanUser;
        renderUserUi();
      }
      toast('Account updated');
    } else {
      await api('/api/dev/users', { method: 'POST', body: JSON.stringify(payload) });
      toast('Account created');
    }
    $('#accountModal').classList.add('hidden');
    await refreshDevConsole();
  } catch (err) {
    toast(err.message, true);
  }
});

socket.on('team:note', () => {
  if (state.view === 'teams') refreshTeamsView();
  else if (state.view === 'dev' && devSubTab === 'teams') refreshDevConsole();
});

// ===== Tuition Hub Controller =====
let tuitionData = null;
let tuitionTab = 'students';
let tuitionBatchFilter = 'all';

function pdfHref(url) {
  return `${url}${url.includes('?') ? '&' : '?'}token=${encodeURIComponent(state.token)}`;
}

async function refreshTuition() {
  try {
    tuitionData = await api('/api/tuition');
    renderTuition();
  } catch (err) {
    toast(`Tuition load failed: ${err.message}`, true);
  }
}

function renderTuition() {
  if (!tuitionData) return;
  const { institute, classFees = [], batches = [], students = [], receipts = [], exams = [], summary } = tuitionData;

  $('#tuitionKpiGrid').innerHTML = `
    <div class="kpi-card">
      <div class="kpi-label">Existing Students</div>
      <div class="kpi-value">${summary.totalStudents}</div>
      <div class="kpi-meta">${summary.paidCount} paid · ${batches.length} batches</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Fees Due</div>
      <div class="kpi-value" style="color:${summary.totalDue > 0 ? 'var(--danger)' : 'var(--accent)'}">${formatINR(summary.totalDue)}</div>
      <div class="kpi-meta">${summary.dueCount} students pending</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Class Fee Plans</div>
      <div class="kpi-value">${classFees.length}</div>
      <div class="kpi-meta">Monthly total ${formatINR(summary.monthlyExpected)}</div>
    </div>
    <div class="kpi-card">
      <div class="kpi-label">Upcoming Exams</div>
      <div class="kpi-value">${summary.upcomingExams ?? summary.totalExams ?? exams.length}</div>
      <div class="kpi-meta">${summary.totalReceipts} receipts generated</div>
    </div>
  `;

  // Populate batch & class fee selects
  $('#tuitionBatchFilter').innerHTML = `<option value="all">All Batches</option>${batches.map((b) => `<option value="${esc(b.id)}"${b.id === tuitionBatchFilter ? ' selected' : ''}>${esc(b.name)}</option>`).join('')}`;
  $('#admitBatchSelect').innerHTML = `<option value="">No batch assigned</option>${batches.map((b) => `<option value="${esc(b.id)}">${esc(b.name)}${b.monthlyFee ? ` (${formatINR(b.monthlyFee)})` : ''}</option>`).join('')}`;
  $('#admitClassFeeSelect').innerHTML = `<option value="">Custom / Manual entry</option>${classFees.map((c) => `<option value="${esc(c.id)}">${esc(c.className)} — ${esc(c.subject)} (${formatINR(c.monthlyFee)}/mo)</option>`).join('')}`;
  $('#examBatchSelect').innerHTML = `<option value="all">All Batches</option>${batches.map((b) => `<option value="${esc(b.id)}">${esc(b.name)}</option>`).join('')}`;

  // Sub-tab visibility
  ['students', 'fees', 'classfees', 'exams', 'batches', 'receipts'].forEach((t) => {
    const el = $(`#ttab-${t}`);
    if (el) el.classList.toggle('hidden', t !== tuitionTab);
  });

  const filteredStudents = tuitionBatchFilter === 'all' ? students : students.filter((s) => s.batchId === tuitionBatchFilter);

  // Students Table
  $('#tuitionStudentsBody').innerHTML = filteredStudents.length ? filteredStudents.map((s) => {
    const due = Number(s.feesDue || 0);
    return `
      <tr>
        <td><strong>${esc(s.studentName)}</strong><div style="font-size:12px;color:var(--muted);font-family:var(--font-mono)">${esc(s.rollNo)}</div></td>
        <td>${esc(s.parentName || 'Parent')}<div style="font-size:12px;color:var(--muted);font-family:var(--font-mono)">${esc(s.parentPhone)}</div></td>
        <td><span class="mini-tag">${esc(s.batchName)}</span>${s.subject ? `<div style="font-size:12px;color:var(--muted);margin-top:3px">${esc(s.subject)}</div>` : ''}</td>
        <td class="num">${formatINR(s.monthlyFee)}</td>
        <td class="num" style="color:${due > 0 ? 'var(--danger)' : '#15803d'};font-weight:700">${due > 0 ? formatINR(due) : 'PAID'}</td>
        <td>
          <div style="display:flex;gap:6px;flex-wrap:wrap">
            ${due > 0 ? `<button class="btn btn-primary btn-sm" data-pay-stu="${esc(s.id)}">Pay</button>` : ''}
            ${due > 0 ? `<button class="btn btn-ghost btn-sm" data-fee-alert="${esc(s.id)}">Fee WA</button>` : ''}
            <button class="btn btn-ghost btn-sm" data-group-alert="${esc(s.id)}">Group Link</button>
            <button class="btn btn-ghost btn-sm" style="color:var(--danger)" data-del-stu="${esc(s.id)}">&times;</button>
          </div>
        </td>
      </tr>
    `;
  }).join('') : '<tr><td colspan="6" style="color:var(--muted);padding:18px 14px">No students yet. Click <strong>+ Admit Student</strong> to add your first student.</td></tr>';

  // Fees Due List
  const dueStudents = filteredStudents.filter((s) => Number(s.feesDue || 0) > 0);
  $('#tuitionFeesList').innerHTML = dueStudents.length ? dueStudents.map((s) => `
    <div class="ar-card">
      <div class="ar-head">
        <div class="ar-title-row">
          <span class="ar-name">${esc(s.studentName)}</span>
          <span class="role-badge suspended">${formatINR(s.feesDue)} DUE</span>
          <span class="mini-tag">${esc(s.batchName)}</span>
        </div>
        <div class="tpl-actions">
          <button class="btn btn-primary btn-sm" data-pay-stu="${esc(s.id)}">Record Payment</button>
          <button class="btn btn-ghost btn-sm" data-fee-alert="${esc(s.id)}">Send Reminder</button>
        </div>
      </div>
      <div class="ar-foot">
        <span>Parent: ${esc(s.parentName || '-')} · ${esc(s.parentPhone)} · Due date: ${esc(s.dueDate || '-')}</span>
        <span>Monthly: ${formatINR(s.monthlyFee)}</span>
      </div>
    </div>
  `).join('') : '<div class="empty-state" style="padding:24px"><h3>No pending fees</h3><p>All students are clear or no students have been added yet.</p></div>';

  // Class-Wise Tuition Fee & Subject List
  $('#tuitionClassFeesList').innerHTML = classFees.length ? classFees.map((c) => `
    <div class="ar-card">
      <div class="ar-head">
        <div class="ar-title-row">
          <span class="ar-name">${esc(c.className)}</span>
          <span class="class-fee-badge">${esc(c.subject)}</span>
          <span class="ar-match-pill">${formatINR(c.monthlyFee)}/mo</span>
          ${Number(c.admissionFee || 0) > 0 ? `<span class="mini-tag">Admission: ${formatINR(c.admissionFee)}</span>` : ''}
        </div>
        <div class="tpl-actions">
          <button class="btn btn-ghost btn-sm" data-edit-cfee="${esc(c.id)}">Edit</button>
          <button class="btn btn-ghost btn-sm" style="color:var(--danger)" data-del-cfee="${esc(c.id)}">Delete</button>
        </div>
      </div>
      ${c.notes ? `<div style="font-size:13px;color:var(--ink-2)">${esc(c.notes)}</div>` : ''}
      <div class="ar-foot">
        <span>Added by ${esc(c.ownerName || 'Teacher')}</span>
        <span>${relTime(c.createdAt)}</span>
      </div>
    </div>
  `).join('') : '<div class="empty-state" style="padding:24px"><h3>No class fee plans yet</h3><p>Click <strong>+ Add Class Fee</strong> to set your fees and subjects for each class.</p></div>';

  // Exams List
  $('#tuitionExamsList').innerHTML = exams.length ? exams.map((e) => {
    const bName = e.batchId === 'all' ? 'All Batches' : (batches.find((b) => b.id === e.batchId)?.name || 'Batch');
    return `
      <div class="ar-card">
        <div class="ar-head">
          <div class="ar-title-row">
            <span class="ar-name">${esc(e.title)}</span>
            <span class="ar-match-pill">${esc(bName)}</span>
            <span class="mini-tag">${esc(e.date)} · ${esc(e.time)}</span>
          </div>
          <div class="tpl-actions">
            <button class="btn btn-primary btn-sm" data-send-exam="${esc(e.id)}" data-exam-batch="${esc(e.batchId)}">Send Exam Alert</button>
            <button class="btn btn-ghost btn-sm" style="color:var(--danger)" data-del-exam="${esc(e.id)}">Delete</button>
          </div>
        </div>
        <div class="ar-reply">${esc(e.subject || '')}${e.room ? ' · ' + esc(e.room) : ''} · Max Marks: ${e.maxMarks}\nSyllabus: ${esc(e.syllabus || 'As taught in class')}</div>
        <div class="ar-foot"><span>${e.alertSentCount || 0} alerts generated/sent</span></div>
      </div>
    `;
  }).join('') : '<div class="empty-state" style="padding:24px"><h3>No exams scheduled</h3><p>Click <strong>+ Add Exam</strong> to create a test and send alerts to your students.</p></div>';

  // Batches & Specific Group Links
  $('#tuitionBatchesList').innerHTML = batches.length ? batches.map((b) => {
    const count = students.filter((s) => s.batchId === b.id).length;
    return `
      <div class="ar-card">
        <div class="ar-head">
          <div class="ar-title-row">
            <span class="ar-name">${esc(b.name)}</span>
            <span class="ar-match-pill">${count} students · ${formatINR(b.monthlyFee)}/mo</span>
          </div>
          <div class="tpl-actions" style="flex-wrap:wrap">
            <button class="btn btn-primary btn-sm" data-send-batch-link="${esc(b.id)}">Send Group Link</button>
            <a class="btn btn-ghost btn-sm" href="${esc(pdfHref(`/api/tuition/students/pdf?batchId=${encodeURIComponent(b.id)}`))}" target="_blank">PDF Roster</a>
            <button class="btn btn-ghost btn-sm" data-edit-batch="${esc(b.id)}">Edit</button>
            <button class="btn btn-ghost btn-sm" style="color:var(--danger)" data-del-batch="${esc(b.id)}">&times;</button>
          </div>
        </div>
        <div style="font-size:13px;color:var(--muted)">${esc(b.subject || 'General')}${b.schedule ? ` · ${esc(b.schedule)}` : ''}</div>
        <div class="ar-reply" style="background:var(--surface)">${b.groupLink ? `<a href="${esc(b.groupLink)}" target="_blank" rel="noopener noreferrer" style="color:var(--accent);font-family:var(--font-mono)">${esc(b.groupLink)}</a>` : 'No group link added yet — click Edit.'}</div>
      </div>
    `;
  }).join('') : '<div class="empty-state" style="padding:24px"><h3>No tuition batches yet</h3><p>Click <strong>+ Add Batch</strong> to create a batch and save its WhatsApp group invite link.</p></div>';

  // Receipts List
  $('#tuitionReceiptsList').innerHTML = receipts.length ? receipts.map((r) => `
    <div class="ar-card">
      <div class="ar-head">
        <div class="ar-title-row">
          <span class="ar-name">${esc(r.studentName)}</span>
          <span class="ar-match-pill">${esc(r.receiptNo)}</span>
          <span class="role-badge${r.balanceDue > 0 ? ' dev' : ''}">${r.type === 'admission' ? 'ADMISSION' : 'FEE'}</span>
        </div>
        <div class="tpl-actions">
          <a class="btn btn-primary btn-sm" href="${esc(pdfHref(`/api/tuition/receipts/${encodeURIComponent(r.id)}/pdf`))}" target="_blank">Open PDF</a>
        </div>
      </div>
      ${(r.issuedByName || r.issuedByAddress) ? `<div class="receipt-issuer-line"><span>Issued by: <strong>${esc(r.issuedByName || 'Account')}</strong></span>${r.issuedByAddress ? `<span>· ${esc(r.issuedByAddress)}</span>` : ''}${r.issuedBySignature ? '<span class="class-fee-badge">Signed</span>' : ''}</div>` : ''}
      <div class="ar-foot">
        <span>${esc(r.batchName)} · Paid ${formatINR(r.amountPaid)} (${esc(r.paymentMode)}) · Due ${formatINR(r.balanceDue)}</span>
        <span>${relTime(r.createdAt)}</span>
      </div>
    </div>
  `).join('') : '<span class="panel-sub">No receipts generated yet.</span>';

  // Institute Form
  const iform = $('#instituteForm');
  if (iform && institute) {
    iform.name.value = institute.name || '';
    iform.teacherName.value = institute.teacherName || '';
    iform.phone.value = institute.phone || '';
    iform.address.value = institute.address || '';
    iform.upiId.value = institute.upiId || '';
  }

  // Row event bindings
  $$('[data-pay-stu]').forEach((btn) => btn.addEventListener('click', () => {
    const s = students.find((x) => x.id === btn.dataset.payStu);
    if (!s) return;
    const f = $('#payFeeForm');
    f.reset();
    f.studentId.value = s.id;
    f.amountPaid.value = s.feesDue || s.monthlyFee;
    $('#payFeeTitle').textContent = `Record Fee · ${s.studentName}`;
    $('#payFeeModal').classList.remove('hidden');
  }));

  $$('[data-fee-alert]').forEach((btn) => btn.addEventListener('click', () => sendTuitionAlert({ type: 'fee_due', studentId: btn.dataset.feeAlert })));
  $$('[data-group-alert]').forEach((btn) => btn.addEventListener('click', () => sendTuitionAlert({ type: 'group_link', studentId: btn.dataset.groupAlert })));
  $$('[data-del-stu]').forEach((btn) => btn.addEventListener('click', async () => {
    if (!confirm('Remove this student?')) return;
    await api(`/api/tuition/students/${encodeURIComponent(btn.dataset.delStu)}`, { method: 'DELETE' });
    await refreshTuition();
    toast('Student removed');
  }));

  $$('[data-edit-cfee]').forEach((btn) => btn.addEventListener('click', () => openClassFeeModal(classFees.find((c) => c.id === btn.dataset.editCfee))));
  $$('[data-del-cfee]').forEach((btn) => btn.addEventListener('click', async () => {
    if (!confirm('Delete this class fee plan?')) return;
    await api(`/api/tuition/class-fees/${encodeURIComponent(btn.dataset.delCfee)}`, { method: 'DELETE' });
    await refreshTuition();
    toast('Class fee removed');
  }));

  $$('[data-send-exam]').forEach((btn) => btn.addEventListener('click', () => sendTuitionAlert({ type: 'exam', examId: btn.dataset.sendExam, batchId: btn.dataset.examBatch })));
  $$('[data-del-exam]').forEach((btn) => btn.addEventListener('click', async () => {
    await api(`/api/tuition/exams/${encodeURIComponent(btn.dataset.delExam)}`, { method: 'DELETE' });
    await refreshTuition();
    toast('Exam deleted');
  }));

  $$('[data-send-batch-link]').forEach((btn) => btn.addEventListener('click', () => sendTuitionAlert({ type: 'group_link', batchId: btn.dataset.sendBatchLink })));
  $$('[data-edit-batch]').forEach((btn) => btn.addEventListener('click', () => openBatchModal(batches.find((b) => b.id === btn.dataset.editBatch))));
  $$('[data-del-batch]').forEach((btn) => btn.addEventListener('click', async () => {
    if (!confirm('Delete this batch?')) return;
    await api(`/api/tuition/batches/${encodeURIComponent(btn.dataset.delBatch)}`, { method: 'DELETE' });
    await refreshTuition();
    toast('Batch deleted');
  }));
}

function showReceiptSuccessModal(title, data) {
  $('#rcpSuccessTitle').textContent = title;
  $('#rcpSuccessBody').innerHTML = `
    <div class="preview-box">
      <div class="preview-label">Receipt ${esc(data.receipt.receiptNo)}${data.receipt.issuedByName ? ` · Issued by ${esc(data.receipt.issuedByName)}` : ''}</div>
      <div class="preview-text">${esc(data.receiptMessage)}</div>
    </div>
    <div class="form-actions split">
      <a class="btn btn-primary" href="${esc(pdfHref(data.pdfUrl))}" target="_blank">Download / Print PDF Receipt</a>
      <a class="btn btn-ghost" href="${esc(data.waLink)}" target="_blank" rel="noopener noreferrer">Send on WhatsApp (wa.me) &rarr;</a>
    </div>
  `;
  $('#receiptSuccessModal').classList.remove('hidden');
}

async function sendTuitionAlert(payload) {
  try {
    const method = (state.mode === 'live' && state.waStatus.state === 'connected') ? 'whatsapp_web' : 'wa_link';
    const res = await api('/api/tuition/alerts/send', {
      method: 'POST',
      body: JSON.stringify({ ...payload, method }),
    });
    const labels = { fee_due: 'Fee Due Alerts', exam: 'Exam Alerts', group_link: 'Batch Group Links' };
    const out = $('#tuitionAlertsOut');
    out.classList.remove('hidden');
    out.innerHTML = `
      <div class="panel-head" style="margin-bottom:8px">
        <div>
          <h2>${labels[res.type] || 'Alerts'} Ready (${res.count})</h2>
          <p class="panel-sub">${method === 'whatsapp_web' ? 'Sent directly via linked WhatsApp Web' : 'Tap any button below to open personalized WhatsApp chat'}</p>
        </div>
        <button class="icon-btn" id="closeAlertsOutBtn">&times;</button>
      </div>
      <div class="ar-list">
        ${res.results.map((r) => `
          <div class="result-row">
            <div><strong>${esc(r.studentName)}</strong> <span class="mini-tag">${esc(r.batchName)}</span> <span style="font-size:12px;color:var(--muted);font-family:var(--font-mono)">${esc(r.parentPhone)}</span></div>
            ${r.ok && r.waLink
              ? `<a class="btn btn-primary btn-sm" href="${esc(r.waLink)}" target="_blank" rel="noopener noreferrer">${method === 'whatsapp_web' ? 'Sent ✓ · View' : 'Open WhatsApp →'}</a>`
              : `<span style="color:var(--danger);font-size:12.5px;font-weight:600">${esc(r.error || 'Failed')}</span>`}
          </div>
        `).join('')}
      </div>
    `;
    $('#closeAlertsOutBtn').addEventListener('click', () => out.classList.add('hidden'));
    toast(`${res.count} ${labels[res.type] || 'alerts'} ready`);
    if (res.type === 'exam') refreshTuition();
  } catch (err) {
    toast(err.message, true);
  }
}

function openBatchModal(batch = null) {
  const f = $('#batchForm');
  f.reset();
  f.id.value = batch?.id || '';
  f.name.value = batch?.name || '';
  f.monthlyFee.value = batch?.monthlyFee ?? 0;
  f.subject.value = batch?.subject || '';
  f.schedule.value = batch?.schedule || '';
  f.groupLink.value = batch?.groupLink || '';
  $('#batchModalTitle').textContent = batch ? `Edit ${batch.name}` : 'Add Batch & Group Link';
  $('#batchModal').classList.remove('hidden');
}

function openClassFeeModal(item = null) {
  const f = $('#classFeeForm');
  f.reset();
  f.id.value = item?.id || '';
  f.className.value = item?.className || '';
  f.subject.value = item?.subject || '';
  f.monthlyFee.value = item?.monthlyFee ?? '';
  f.admissionFee.value = item?.admissionFee ?? 0;
  f.notes.value = item?.notes || '';
  $('#classFeeModalTitle').textContent = item ? `Edit ${item.className} · ${item.subject}` : 'Add Class Fee & Subject';
  $('#classFeeModal').classList.remove('hidden');
}

$('#tuitionSubTabs').querySelectorAll('button').forEach((btn) => {
  btn.addEventListener('click', () => {
    tuitionTab = btn.dataset.ttab;
    $('#tuitionSubTabs').querySelectorAll('button').forEach((b) => b.classList.toggle('active', b === btn));
    renderTuition();
  });
});

$('#tuitionBatchFilter').addEventListener('change', (e) => {
  tuitionBatchFilter = e.target.value;
  renderTuition();
});

$('#downloadRosterPdfBtn').addEventListener('click', () => {
  window.open(pdfHref(`/api/tuition/students/pdf?batchId=${encodeURIComponent(tuitionBatchFilter)}`), '_blank');
});

let admitPaidEdited = false;

$('#openAdmitModalBtn').addEventListener('click', () => {
  const f = $('#admitForm');
  f.reset();
  admitPaidEdited = false;
  const firstFee = tuitionData?.classFees?.[0];
  const firstBatch = tuitionData?.batches?.[0];
  if (firstFee) {
    $('#admitClassFeeSelect').value = firstFee.id;
    $('#admitClassName').value = firstFee.className || '';
    $('#admitSubject').value = firstFee.subject || '';
    $('#admitAdmFee').value = Number(firstFee.admissionFee || 0);
    $('#admitMonthlyFee').value = Number(firstFee.monthlyFee || 0);
    $('#admitPaidNow').value = Number(firstFee.admissionFee || 0) + Number(firstFee.monthlyFee || 0);
  } else if (firstBatch) {
    $('#admitBatchSelect').value = firstBatch.id;
    $('#admitClassName').value = firstBatch.name || '';
    $('#admitSubject').value = firstBatch.subject || '';
    $('#admitMonthlyFee').value = Number(firstBatch.monthlyFee || 0);
    $('#admitPaidNow').value = Number(firstBatch.monthlyFee || 0);
  }
  $('#admitModal').classList.remove('hidden');
});

$('#admitClassFeeSelect').addEventListener('change', (e) => {
  const cf = tuitionData?.classFees?.find((x) => x.id === e.target.value);
  if (cf) {
    $('#admitClassName').value = cf.className || '';
    $('#admitSubject').value = cf.subject || '';
    $('#admitAdmFee').value = Number(cf.admissionFee || 0);
    $('#admitMonthlyFee').value = Number(cf.monthlyFee || 0);
    admitPaidEdited = false;
    $('#admitPaidNow').value = Number(cf.admissionFee || 0) + Number(cf.monthlyFee || 0);
  }
});

$('#admitBatchSelect').addEventListener('change', (e) => {
  const b = tuitionData?.batches?.find((x) => x.id === e.target.value);
  if (b && !$('#admitClassFeeSelect').value) {
    if (!$('#admitClassName').value.trim()) $('#admitClassName').value = b.name || '';
    if (!$('#admitSubject').value.trim()) $('#admitSubject').value = b.subject || '';
    $('#admitMonthlyFee').value = Number(b.monthlyFee || 0);
    if (!admitPaidEdited) {
      $('#admitPaidNow').value = Number($('#admitAdmFee').value || 0) + Number(b.monthlyFee || 0);
    }
  }
});

$('#admitPaidNow').addEventListener('input', () => { admitPaidEdited = true; });
['#admitAdmFee', '#admitMonthlyFee'].forEach((sel) => {
  $(sel).addEventListener('input', () => {
    if (!admitPaidEdited) {
      $('#admitPaidNow').value = Number($('#admitAdmFee').value || 0) + Number($('#admitMonthlyFee').value || 0);
    }
  });
});

document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') {
    $$('.modal-backdrop:not(.hidden)').forEach((m) => m.classList.add('hidden'));
  }
});

$$('.modal-backdrop').forEach((backdrop) => {
  backdrop.addEventListener('click', (e) => {
    if (e.target === backdrop) backdrop.classList.add('hidden');
  });
});

$('#admitForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  try {
    const res = await api('/api/tuition/students/admit', {
      method: 'POST',
      body: JSON.stringify({
        studentName: fd.get('studentName'),
        parentName: fd.get('parentName'),
        parentPhone: fd.get('parentPhone'),
        studentPhone: fd.get('studentPhone'),
        classFeeId: fd.get('classFeeId') || '',
        batchId: fd.get('batchId') || '',
        className: fd.get('className') || '',
        subject: fd.get('subject') || '',
        paymentMode: fd.get('paymentMode'),
        admissionFee: Number(fd.get('admissionFee') || 0),
        monthlyFee: Number(fd.get('monthlyFee') || 0),
        amountPaid: Number(fd.get('amountPaid') || 0),
        notes: fd.get('notes'),
      }),
    });
    $('#admitModal').classList.add('hidden');
    await refreshTuition();
    showReceiptSuccessModal(`Admission Successful — ${res.student.studentName}`, res);
  } catch (err) {
    toast(err.message, true);
  }
});

$('#payFeeForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  const studentId = fd.get('studentId');
  try {
    const res = await api(`/api/tuition/students/${encodeURIComponent(studentId)}/pay`, {
      method: 'POST',
      body: JSON.stringify({
        amountPaid: Number(fd.get('amountPaid') || 0),
        paymentMode: fd.get('paymentMode'),
        notes: fd.get('notes'),
      }),
    });
    $('#payFeeModal').classList.add('hidden');
    await refreshTuition();
    showReceiptSuccessModal(`Fee Receipt — ${res.student.studentName}`, res);
  } catch (err) {
    toast(err.message, true);
  }
});

$('#openClassFeeModalBtn')?.addEventListener('click', () => openClassFeeModal());
$('#classFeeForm')?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  try {
    await api('/api/tuition/class-fees', {
      method: 'POST',
      body: JSON.stringify({
        id: fd.get('id') || undefined,
        className: fd.get('className'),
        subject: fd.get('subject'),
        monthlyFee: Number(fd.get('monthlyFee') || 0),
        admissionFee: Number(fd.get('admissionFee') || 0),
        notes: fd.get('notes'),
      }),
    });
    $('#classFeeModal').classList.add('hidden');
    await refreshTuition();
    toast('Class fee plan saved');
  } catch (err) {
    toast(err.message, true);
  }
});

async function runFeeCycle() {
  if (!confirm(`Add 1 month's tuition fee due for ${tuitionBatchFilter === 'all' ? 'ALL students' : 'selected batch'}?`)) return;
  const res = await api('/api/tuition/fees/add-cycle', { method: 'POST', body: JSON.stringify({ batchId: tuitionBatchFilter }) });
  await refreshTuition();
  toast(`Added monthly fee due to ${res.updated} students`);
}
$('#addFeeCycleBtn').addEventListener('click', runFeeCycle);
$('#addFeeCycleBtn2').addEventListener('click', runFeeCycle);
$('#sendAllFeeAlertsBtn').addEventListener('click', () => sendTuitionAlert({ type: 'fee_due', batchId: tuitionBatchFilter }));

$('#openExamModalBtn').addEventListener('click', () => {
  $('#examForm').reset();
  const d = new Date();
  d.setDate(d.getDate() + 3);
  $('#examForm').date.value = d.toISOString().slice(0, 10);
  $('#examModal').classList.remove('hidden');
});

$('#examForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  try {
    await api('/api/tuition/exams', {
      method: 'POST',
      body: JSON.stringify({
        title: fd.get('title'),
        batchId: fd.get('batchId'),
        subject: fd.get('subject'),
        date: fd.get('date'),
        time: fd.get('time'),
        room: fd.get('room'),
        maxMarks: Number(fd.get('maxMarks') || 40),
        syllabus: fd.get('syllabus'),
      }),
    });
    $('#examModal').classList.add('hidden');
    await refreshTuition();
    toast('Exam scheduled');
  } catch (err) {
    toast(err.message, true);
  }
});

$('#openBatchModalBtn').addEventListener('click', () => openBatchModal());
$('#batchForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  try {
    await api('/api/tuition/batches', {
      method: 'POST',
      body: JSON.stringify({
        id: fd.get('id') || undefined,
        name: fd.get('name'),
        monthlyFee: Number(fd.get('monthlyFee') || 0),
        subject: fd.get('subject'),
        schedule: fd.get('schedule'),
        groupLink: fd.get('groupLink'),
      }),
    });
    $('#batchModal').classList.add('hidden');
    await refreshTuition();
    toast('Batch saved');
  } catch (err) {
    toast(err.message, true);
  }
});

$('#instituteForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const fd = new FormData(e.target);
  try {
    await api('/api/tuition/institute', {
      method: 'PATCH',
      body: JSON.stringify({
        name: fd.get('name'),
        teacherName: fd.get('teacherName'),
        phone: fd.get('phone'),
        address: fd.get('address'),
        upiId: fd.get('upiId'),
      }),
    });
    await refreshTuition();
    toast('Institute profile saved');
  } catch (err) {
    toast(err.message, true);
  }
});

socket.on('crm:tuition_refresh', () => {
  if (state.view === 'tuition') refreshTuition();
});

bootstrap().catch((err) => {
  console.error(err);
  showAuthOverlay('user');
});
