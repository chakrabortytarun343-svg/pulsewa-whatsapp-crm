import fs from 'node:fs/promises';
import path from 'node:path';
import crypto from 'node:crypto';
import {
  DEFAULT_USER_PERMISSIONS,
  ADMIN_PERMISSIONS,
  DEV_PERMISSIONS,
  defaultPermissionsForRole,
  normalizeRole,
  hashPassword,
  publicUser,
  validateSignatureDataUrl,
} from './auth.js';

const DATA_DIR = path.resolve(process.cwd(), 'data');
const STORE_PATH = path.join(DATA_DIR, 'crm-store.json');

export const PIPELINE_STAGES = [
  { key: 'new', label: 'New Lead', color: '#0284c7' },
  { key: 'qualified', label: 'Qualified', color: '#0d9488' },
  { key: 'proposal', label: 'Proposal Sent', color: '#d97706' },
  { key: 'followup', label: 'Follow-up', color: '#ea580c' },
  { key: 'won', label: 'Won / Closed', color: '#16a34a' },
  { key: 'lost', label: 'Lost', color: '#64748b' },
];

export const TAG_PALETTE = {
  'VIP': '#0f766e',
  'Hot Lead': '#dc2626',
  'Quote Sent': '#d97706',
  'Catalog': '#0284c7',
  'Support': '#475569',
  'Follow-up': '#ea580c',
  'Wholesale': '#15803d',
  'Repeat': '#0e7490',
};

function makeId(prefix = 'id') {
  return `${prefix}_${crypto.randomBytes(5).toString('hex')}`;
}

function daysAgo(days, hour = 10, minute = 0) {
  const d = new Date();
  d.setDate(d.getDate() - days);
  d.setHours(hour, minute, Math.floor(Math.random() * 50), 0);
  return d.toISOString();
}

function createDemoDataset() {
  return { chats: {} };
}

function defaultTemplates() {
  return [];
}

function defaultCampaigns() {
  return [];
}

function defaultAutoReplies() {
  return [];
}

function defaultTeams() {
  const now = new Date().toISOString();
  return [
    {
      id: 'team_main',
      name: 'Main Team',
      branch: '',
      description: 'Shared workspace for co-admins and teachers.',
      leadId: 'usr_dev_01',
      collabMode: true,
      sharedInbox: true,
      sharedStudents: true,
      createdAt: now,
      notes: [],
    },
  ];
}

function defaultUsers() {
  const now = new Date().toISOString();
  const devCreds = hashPassword('dev123');
  return [
    {
      id: 'usr_dev_01',
      username: 'dev',
      displayName: 'Developer',
      address: '',
      signatureDataUrl: '',
      role: 'dev',
      teamId: 'team_main',
      teamRole: 'lead',
      passwordHash: devCreds.hash,
      salt: devCreds.salt,
      active: true,
      permissions: { ...DEV_PERMISSIONS },
      notes: '',
      createdAt: now,
      lastLoginAt: null,
    },
  ];
}

function createInitialStore() {
  return {
    version: 3,
    mode: 'demo',
    settings: {
      workspaceName: 'PulseWA Tuition CRM',
      defaultAgent: '',
      agents: [],
      defaultShareLink: '',
      safeDelayMs: 2500,
      autoReplyEnabled: true,
      autoReplyDelayMs: 1200,
      teamCollabEnabled: true,
    },
    demo: { chats: {} },
    live: { chats: {} },
    templates: [],
    campaigns: [],
    autoReplies: [],
    teams: defaultTeams(),
    users: defaultUsers(),
    auditLog: [],
  };
}

let state = null;
let writeQueue = Promise.resolve();

async function persist() {
  await fs.mkdir(DATA_DIR, { recursive: true, mode: 0o700 });
  try { await fs.chmod(DATA_DIR, 0o700); } catch {}
  const tmpPath = `${STORE_PATH}.tmp`;
  const payload = JSON.stringify(state, null, 2);
  writeQueue = writeQueue.then(async () => {
    await fs.writeFile(tmpPath, payload, { encoding: 'utf8', mode: 0o600 });
    await fs.rename(tmpPath, STORE_PATH);
    try { await fs.chmod(STORE_PATH, 0o600); } catch {}
  });
  return writeQueue;
}

export async function initStore() {
  await fs.mkdir(DATA_DIR, { recursive: true });
  try {
    const raw = await fs.readFile(STORE_PATH, 'utf8');
    state = JSON.parse(raw);
    if (!state.demo) state.demo = createDemoDataset();
    if (!state.live) state.live = { chats: {} };
    if (!state.templates) state.templates = defaultTemplates();
    if (!state.campaigns) state.campaigns = defaultCampaigns();
    if (!state.autoReplies) state.autoReplies = defaultAutoReplies();
    if (!Array.isArray(state.teams) || !state.teams.length) state.teams = defaultTeams();
    if (!Array.isArray(state.users) || !state.users.length) state.users = defaultUsers();
    if (!Array.isArray(state.auditLog)) state.auditLog = [];
    if (!state.settings) state.settings = createInitialStore().settings;
    if (state.settings.autoReplyEnabled === undefined) state.settings.autoReplyEnabled = true;
    if (state.settings.autoReplyDelayMs === undefined) state.settings.autoReplyDelayMs = 1200;
    if (state.settings.teamCollabEnabled === undefined) state.settings.teamCollabEnabled = true;
    if (!state.mode) state.mode = 'demo';
    // Migrate legacy accounts missing fields
    const fallbackTeam = state.teams[0]?.id || '';
    for (const u of state.users) {
      if (u.teamId === undefined) u.teamId = fallbackTeam;
      if (!u.teamRole) u.teamRole = u.role === 'dev' || u.role === 'admin' ? 'lead' : 'member';
      if (u.address === undefined) u.address = '';
      if (u.signatureDataUrl === undefined) u.signatureDataUrl = '';
    }
    if ((state.version || 1) < 3) {
      const fakeNotes = new Set(['tnote_1', 'tnote_2']);
      for (const t of state.teams) {
        if (Array.isArray(t.notes)) t.notes = t.notes.filter((n) => !fakeNotes.has(n.id));
      }
      state.version = 3;
      await persist();
    }
  } catch {
    state = createInitialStore();
    await persist();
  }
  return state;
}

export function getMode() {
  return state.mode;
}

export async function setMode(mode) {
  state.mode = mode === 'live' ? 'live' : 'demo';
  await persist();
  return state.mode;
}

export function getSettings() {
  return state.settings;
}

export async function updateSettings(patch) {
  state.settings = { ...state.settings, ...patch };
  await persist();
  return state.settings;
}

export function getDataset(mode = state.mode) {
  return state[mode === 'live' ? 'live' : 'demo'];
}

function summarizeChat(chat) {
  return {
    id: chat.id,
    name: chat.name,
    phone: chat.phone,
    company: chat.company || '',
    email: chat.email || '',
    stage: chat.stage || 'new',
    dealValue: Number(chat.dealValue || 0),
    owner: chat.owner || state.settings.defaultAgent,
    tags: Array.isArray(chat.tags) ? chat.tags : [],
    starred: Boolean(chat.starred),
    unreadCount: Number(chat.unreadCount || 0),
    notesCount: Array.isArray(chat.notes) ? chat.notes.length : 0,
    messageCount: Array.isArray(chat.messages) ? chat.messages.length : 0,
    lastMessageText: chat.lastMessageText || '',
    lastMessageAt: chat.lastMessageAt || '',
    lastMessageFromMe: Boolean(chat.lastMessageFromMe),
    isGroup: Boolean(chat.isGroup),
  };
}

export function listConversations(filters = {}, mode = state.mode) {
  const dataset = getDataset(mode);
  const q = String(filters.q || '').trim().toLowerCase();
  const stage = filters.stage || '';
  const tag = filters.tag || '';
  const owner = filters.owner || '';
  const bucket = filters.bucket || 'all';

  let list = Object.values(dataset.chats);

  if (bucket === 'unread') list = list.filter((c) => (c.unreadCount || 0) > 0);
  if (bucket === 'needs_reply') list = list.filter((c) => !c.lastMessageFromMe && (c.messages?.length || 0) > 0);
  if (bucket === 'starred') list = list.filter((c) => c.starred);

  if (stage && stage !== 'all') list = list.filter((c) => c.stage === stage);
  if (tag && tag !== 'all') list = list.filter((c) => (c.tags || []).includes(tag));
  if (owner && owner !== 'all') list = list.filter((c) => c.owner === owner);

  if (q) {
    list = list.filter((c) => {
      if ((c.name || '').toLowerCase().includes(q)) return true;
      if ((c.phone || '').toLowerCase().includes(q)) return true;
      if ((c.company || '').toLowerCase().includes(q)) return true;
      if ((c.lastMessageText || '').toLowerCase().includes(q)) return true;
      return (c.messages || []).some((m) => (m.text || '').toLowerCase().includes(q));
    });
  }

  list.sort((a, b) => new Date(b.lastMessageAt || 0) - new Date(a.lastMessageAt || 0));
  return list.map(summarizeChat);
}

export function getConversation(chatId, mode = state.mode) {
  const dataset = getDataset(mode);
  return dataset.chats[chatId] || null;
}

export function formatPhoneFromJid(jid = '') {
  const bare = String(jid).split('@')[0].split(':')[0].replace(/\D/g, '');
  if (!bare) return jid;
  if (bare.startsWith('91') && bare.length === 12) {
    return `+91 ${bare.slice(2, 7)} ${bare.slice(7)}`;
  }
  return `+${bare}`;
}

export async function upsertConversation(data, mode = state.mode) {
  const dataset = getDataset(mode);
  const existing = dataset.chats[data.id];
  if (existing) {
    dataset.chats[data.id] = {
      ...existing,
      name: data.name && data.name !== data.id ? data.name : existing.name,
      phone: data.phone || existing.phone,
      isGroup: data.isGroup ?? existing.isGroup,
      unreadCount: data.unreadCount ?? existing.unreadCount,
    };
  } else {
    dataset.chats[data.id] = {
      id: data.id,
      name: data.name || formatPhoneFromJid(data.id),
      phone: data.phone || (data.id.endsWith('@g.us') ? 'Group chat' : formatPhoneFromJid(data.id)),
      company: data.company || '',
      email: data.email || '',
      stage: data.stage || 'new',
      dealValue: Number(data.dealValue || 0),
      owner: data.owner || state.settings.defaultAgent,
      tags: Array.isArray(data.tags) ? data.tags : [],
      starred: Boolean(data.starred),
      unreadCount: Number(data.unreadCount || 0),
      notes: [],
      lastMessageText: data.lastMessageText || '',
      lastMessageAt: data.lastMessageAt || new Date().toISOString(),
      lastMessageFromMe: Boolean(data.lastMessageFromMe),
      messages: [],
      isGroup: Boolean(data.isGroup || data.id.endsWith('@g.us')),
    };
  }
  await persist();
  return dataset.chats[data.id];
}

export async function appendMessage(chatId, message, mode = state.mode, chatHints = {}) {
  const dataset = getDataset(mode);
  if (!dataset.chats[chatId]) {
    dataset.chats[chatId] = {
      id: chatId,
      name: chatHints.name || formatPhoneFromJid(chatId),
      phone: chatHints.phone || (chatId.endsWith('@g.us') ? 'Group chat' : formatPhoneFromJid(chatId)),
      company: '',
      email: '',
      stage: 'new',
      dealValue: 0,
      owner: state.settings.defaultAgent,
      tags: [],
      starred: false,
      unreadCount: 0,
      notes: [],
      lastMessageText: '',
      lastMessageAt: message.timestamp,
      lastMessageFromMe: Boolean(message.fromMe),
      messages: [],
      isGroup: chatId.endsWith('@g.us'),
    };
  }

  const chat = dataset.chats[chatId];
  const exists = chat.messages.some((m) => m.id === message.id);
  if (!exists) {
    chat.messages.push(message);
    chat.messages.sort((a, b) => new Date(a.timestamp) - new Date(b.timestamp));
    // Keep last 400 messages per chat for fast JSON persistence
    if (chat.messages.length > 400) {
      chat.messages = chat.messages.slice(-400);
    }
  }

  const latest = chat.messages[chat.messages.length - 1];
  if (latest) {
    chat.lastMessageText = latest.text;
    chat.lastMessageAt = latest.timestamp;
    chat.lastMessageFromMe = Boolean(latest.fromMe);
  }

  if (chatHints.incrementUnread && !message.fromMe) {
    chat.unreadCount = (chat.unreadCount || 0) + 1;
  }
  if (chatHints.name && chat.name === formatPhoneFromJid(chatId)) {
    chat.name = chatHints.name;
  }

  await persist();
  return { chat: summarizeChat(chat), message };
}

export async function updateConversationMeta(chatId, patch, mode = state.mode) {
  const dataset = getDataset(mode);
  const chat = dataset.chats[chatId];
  if (!chat) return null;

  const allowed = ['name', 'company', 'email', 'stage', 'dealValue', 'owner', 'tags', 'starred', 'unreadCount'];
  for (const key of allowed) {
    if (patch[key] !== undefined) {
      chat[key] = key === 'dealValue' ? Number(patch[key] || 0) : patch[key];
    }
  }
  await persist();
  return chat;
}

export async function addNote(chatId, text, author, mode = state.mode) {
  const dataset = getDataset(mode);
  const chat = dataset.chats[chatId];
  if (!chat) return null;
  if (!Array.isArray(chat.notes)) chat.notes = [];
  const note = {
    id: makeId('note'),
    text: String(text).trim(),
    author: author || state.settings.defaultAgent,
    createdAt: new Date().toISOString(),
  };
  chat.notes.unshift(note);
  await persist();
  return note;
}

export async function deleteNote(chatId, noteId, mode = state.mode) {
  const dataset = getDataset(mode);
  const chat = dataset.chats[chatId];
  if (!chat || !Array.isArray(chat.notes)) return false;
  chat.notes = chat.notes.filter((n) => n.id !== noteId);
  await persist();
  return true;
}

export function listTemplates() {
  return [...state.templates].sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt));
}

export async function saveTemplate(tpl) {
  const now = new Date().toISOString();
  if (tpl.id) {
    const idx = state.templates.findIndex((t) => t.id === tpl.id);
    if (idx >= 0) {
      state.templates[idx] = {
        ...state.templates[idx],
        name: tpl.name ?? state.templates[idx].name,
        category: tpl.category ?? state.templates[idx].category,
        body: tpl.body ?? state.templates[idx].body,
        updatedAt: now,
      };
      await persist();
      return state.templates[idx];
    }
  }
  const created = {
    id: makeId('tpl'),
    name: String(tpl.name || 'Untitled Template').trim(),
    category: String(tpl.category || 'General').trim(),
    body: String(tpl.body || '').trim(),
    usageCount: 0,
    updatedAt: now,
  };
  state.templates.unshift(created);
  await persist();
  return created;
}

export async function incrementTemplateUsage(templateId) {
  const tpl = state.templates.find((t) => t.id === templateId);
  if (!tpl) return;
  tpl.usageCount = (tpl.usageCount || 0) + 1;
  tpl.updatedAt = new Date().toISOString();
  await persist();
}

export async function deleteTemplate(id) {
  state.templates = state.templates.filter((t) => t.id !== id);
  await persist();
  return true;
}

export function listCampaigns() {
  return [...state.campaigns].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
}

export async function recordCampaign(campaign) {
  const entry = {
    id: makeId('cmp'),
    createdAt: new Date().toISOString(),
    ...campaign,
  };
  state.campaigns.unshift(entry);
  await persist();
  return entry;
}

export async function resetDemoData() {
  state.demo = createDemoDataset();
  state.templates = defaultTemplates();
  state.campaigns = defaultCampaigns();
  state.autoReplies = defaultAutoReplies();
  await persist();
  return true;
}

export function listAutoReplies() {
  return [...(state.autoReplies || [])].sort(
    (a, b) => new Date(b.updatedAt || 0) - new Date(a.updatedAt || 0)
  );
}

export async function saveAutoReply(rule) {
  if (!Array.isArray(state.autoReplies)) state.autoReplies = [];
  const now = new Date().toISOString();
  const validTypes = new Set(['exact', 'starts_with', 'contains', 'any']);
  const matchType = validTypes.has(rule.matchType) ? rule.matchType : 'contains';
  const keyword = matchType === 'any' ? '' : String(rule.keyword || '').trim();
  const reply = String(rule.reply || '').trim();
  const cooldownMin = Math.max(0, Math.min(1440, Number(rule.cooldownMin ?? 15)));

  if (rule.id) {
    const idx = state.autoReplies.findIndex((r) => r.id === rule.id);
    if (idx >= 0) {
      state.autoReplies[idx] = {
        ...state.autoReplies[idx],
        name: rule.name !== undefined ? String(rule.name).trim() || 'Custom Reply' : state.autoReplies[idx].name,
        matchType: rule.matchType !== undefined ? matchType : state.autoReplies[idx].matchType,
        keyword: rule.keyword !== undefined || rule.matchType !== undefined ? keyword : state.autoReplies[idx].keyword,
        reply: rule.reply !== undefined ? reply : state.autoReplies[idx].reply,
        enabled: rule.enabled !== undefined ? Boolean(rule.enabled) : state.autoReplies[idx].enabled,
        skipGroups: rule.skipGroups !== undefined ? Boolean(rule.skipGroups) : state.autoReplies[idx].skipGroups,
        cooldownMin: rule.cooldownMin !== undefined ? cooldownMin : state.autoReplies[idx].cooldownMin,
        updatedAt: now,
      };
      await persist();
      return state.autoReplies[idx];
    }
  }

  const created = {
    id: makeId('ar'),
    name: String(rule.name || (matchType === 'any' ? 'Default Auto-Reply' : 'Custom Reply')).trim(),
    matchType,
    keyword,
    reply,
    enabled: rule.enabled !== undefined ? Boolean(rule.enabled) : true,
    skipGroups: rule.skipGroups !== undefined ? Boolean(rule.skipGroups) : true,
    cooldownMin,
    hitCount: 0,
    lastTriggeredAt: null,
    updatedAt: now,
  };
  state.autoReplies.unshift(created);
  await persist();
  return created;
}

export async function deleteAutoReply(id) {
  if (!Array.isArray(state.autoReplies)) return true;
  state.autoReplies = state.autoReplies.filter((r) => r.id !== id);
  await persist();
  return true;
}

function ruleMatches(rule, textLower) {
  if (rule.matchType === 'any') return true;
  const terms = String(rule.keyword || '')
    .split(',')
    .map((t) => t.trim().toLowerCase())
    .filter(Boolean);
  if (!terms.length) return false;
  if (rule.matchType === 'exact') {
    return terms.some((t) => textLower === t);
  }
  if (rule.matchType === 'starts_with') {
    return terms.some((t) => textLower.startsWith(t));
  }
  return terms.some((t) => textLower.includes(t));
}

export function matchAutoReply(text, isGroup = false) {
  if (!state.settings?.autoReplyEnabled) return null;
  const clean = String(text || '').trim().toLowerCase();
  if (!clean) return null;
  const rules = (state.autoReplies || []).filter((r) => r.enabled && r.reply && !(isGroup && r.skipGroups !== false));
  const priority = ['exact', 'starts_with', 'contains', 'any'];
  for (const type of priority) {
    const found = rules.find((r) => r.matchType === type && ruleMatches(r, clean));
    if (found) return found;
  }
  return null;
}

export async function recordAutoReplyHit(ruleId) {
  const rule = (state.autoReplies || []).find((r) => r.id === ruleId);
  if (!rule) return null;
  rule.hitCount = (rule.hitCount || 0) + 1;
  rule.lastTriggeredAt = new Date().toISOString();
  await persist();
  return rule;
}

// Account & Developer Management Helpers
export function listUsers() {
  return (state.users || []).map(publicUser);
}

export function findUserByUsername(username) {
  const clean = String(username || '').trim().toLowerCase();
  if (!clean) return null;
  return (state.users || []).find((u) => String(u.username || '').toLowerCase() === clean) || null;
}

export function findUserById(userId) {
  return (state.users || []).find((u) => u.id === userId) || null;
}

export async function recordUserLogin(userId) {
  const u = findUserById(userId);
  if (!u) return null;
  u.lastLoginAt = new Date().toISOString();
  await persist();
  return publicUser(u);
}

export async function createUserAccount({ username, displayName, address = '', signatureDataUrl = '', password, role = 'user', teamId = '', teamRole = 'member', permissions, notes = '' }) {
  const cleanUser = String(username || '').trim().toLowerCase().replace(/[^a-z0-9._-]/g, '');
  if (!cleanUser || cleanUser.length < 2) {
    throw new Error('Username must be at least 2 characters (letters, numbers, ., _, -).');
  }
  if (findUserByUsername(cleanUser)) {
    throw new Error(`Username "${cleanUser}" already exists.`);
  }
  if (!password || String(password).length < 4) {
    throw new Error('Password must be at least 4 characters.');
  }
  const normalizedRole = normalizeRole(role);
  const validTeamId = teamId && findTeam(teamId) ? teamId : (state.teams?.[0]?.id || '');
  const cleanSig = validateSignatureDataUrl(signatureDataUrl);
  const creds = hashPassword(String(password));
  const account = {
    id: makeId('usr'),
    username: cleanUser,
    displayName: String(displayName || cleanUser).trim(),
    address: String(address || '').trim(),
    signatureDataUrl: cleanSig,
    role: normalizedRole,
    teamId: validTeamId,
    teamRole: teamRole === 'lead' || normalizedRole !== 'user' ? 'lead' : 'member',
    passwordHash: creds.hash,
    salt: creds.salt,
    active: true,
    permissions: normalizedRole === 'dev'
      ? { ...DEV_PERMISSIONS }
      : { ...defaultPermissionsForRole(normalizedRole), ...(permissions || {}) },
    notes: String(notes || '').trim(),
    createdAt: new Date().toISOString(),
    lastLoginAt: null,
  };
  if (!Array.isArray(state.users)) state.users = [];
  state.users.push(account);
  await persist();
  return publicUser(account);
}

export async function updateUserAccount(userId, patch = {}, actorId = null) {
  const u = findUserById(userId);
  if (!u) throw new Error('Account not found.');

  // Guard: never remove the last active developer account
  const nextRole = patch.role !== undefined ? normalizeRole(patch.role) : normalizeRole(u.role);
  const nextActive = patch.active !== undefined ? Boolean(patch.active) : u.active !== false;
  if (normalizeRole(u.role) === 'dev' && (nextRole !== 'dev' || !nextActive)) {
    const otherActiveDevs = (state.users || []).filter(
      (x) => x.id !== u.id && normalizeRole(x.role) === 'dev' && x.active !== false
    );
    if (!otherActiveDevs.length) {
      throw new Error('Cannot disable or demote the last active developer account.');
    }
  }
  if (u.id === actorId && !nextActive) {
    throw new Error('You cannot suspend your own currently signed-in account.');
  }

  if (patch.username !== undefined) {
    const cleanUser = String(patch.username || '').trim().toLowerCase().replace(/[^a-z0-9._-]/g, '');
    if (cleanUser.length < 2) {
      throw new Error('Username must be at least 2 characters (letters, numbers, ., _, -).');
    }
    const conflict = (state.users || []).find(
      (x) => x.id !== u.id && String(x.username || '').toLowerCase() === cleanUser
    );
    if (conflict) {
      throw new Error(`Username "${cleanUser}" is already taken.`);
    }
    u.username = cleanUser;
  }
  if (patch.displayName !== undefined) u.displayName = String(patch.displayName).trim() || u.username;
  if (patch.address !== undefined) u.address = String(patch.address || '').trim();
  if (patch.signatureDataUrl !== undefined) {
    u.signatureDataUrl = validateSignatureDataUrl(patch.signatureDataUrl);
  }
  if (patch.notes !== undefined) u.notes = String(patch.notes).trim();
  if (patch.teamId !== undefined) {
    u.teamId = patch.teamId && findTeam(patch.teamId) ? patch.teamId : '';
  }
  if (patch.teamRole === 'lead' || patch.teamRole === 'member') {
    u.teamRole = patch.teamRole;
  }
  const prevRole = normalizeRole(u.role);
  u.role = nextRole;
  u.active = nextActive;

  if (u.role === 'dev') {
    u.permissions = { ...DEV_PERMISSIONS };
    u.teamRole = 'lead';
  } else if (u.role === 'admin') {
    const base = prevRole === 'admin' ? (u.permissions || {}) : ADMIN_PERMISSIONS;
    u.permissions = {
      ...ADMIN_PERMISSIONS,
      ...base,
      ...(patch.permissions && typeof patch.permissions === 'object' ? patch.permissions : {}),
      canManageTeam: true,
    };
    if (prevRole === 'user') u.teamRole = 'lead';
  } else if (patch.permissions && typeof patch.permissions === 'object') {
    u.permissions = {
      ...DEFAULT_USER_PERMISSIONS,
      ...(u.permissions || {}),
      ...patch.permissions,
      canManageTeam: false,
    };
  } else if (prevRole !== 'user') {
    u.permissions = { ...DEFAULT_USER_PERMISSIONS, canManageTeam: false };
    u.teamRole = 'member';
  }

  if (patch.password !== undefined && String(patch.password).length > 0) {
    if (String(patch.password).length < 4) {
      throw new Error('New password must be at least 4 characters.');
    }
    const creds = hashPassword(String(patch.password));
    u.salt = creds.salt;
    u.passwordHash = creds.hash;
  }

  await persist();
  return publicUser(u);
}

export async function deleteUserAccount(userId, actorId = null) {
  const u = findUserById(userId);
  if (!u) throw new Error('Account not found.');
  if (u.id === actorId) {
    throw new Error('You cannot delete your own currently signed-in account.');
  }
  if (normalizeRole(u.role) === 'dev') {
    const otherDevs = (state.users || []).filter((x) => x.id !== u.id && normalizeRole(x.role) === 'dev' && x.active !== false);
    if (!otherDevs.length) {
      throw new Error('Cannot delete the last active developer account.');
    }
  }
  state.users = state.users.filter((x) => x.id !== userId);
  await persist();
  return true;
}

// Team Workspace & Admin Collaboration Helpers
export function findTeam(teamId) {
  if (!teamId) return null;
  return (state.teams || []).find((t) => t.id === teamId) || null;
}

function hydrateTeam(team) {
  const members = (state.users || [])
    .filter((u) => u.teamId === team.id)
    .map(publicUser);
  const adminsCount = members.filter((m) => m.role === 'admin' || m.role === 'dev').length;
  return {
    id: team.id,
    name: team.name,
    branch: team.branch || '',
    description: team.description || '',
    leadId: team.leadId || '',
    collabMode: team.collabMode !== false,
    sharedInbox: team.sharedInbox !== false,
    sharedStudents: team.sharedStudents !== false,
    createdAt: team.createdAt || null,
    memberCount: members.length,
    adminsCount,
    members,
    notes: Array.isArray(team.notes) ? team.notes : [],
  };
}

export function listTeams(forUser = null) {
  const all = state.teams || [];
  if (!forUser || normalizeRole(forUser.role) === 'dev') {
    return all.map(hydrateTeam);
  }
  // Admins and users see their own team (or all collaborative teams if none assigned)
  const own = forUser.teamId ? all.filter((t) => t.id === forUser.teamId) : [];
  if (own.length) return own.map(hydrateTeam);
  return all.slice(0, 1).map(hydrateTeam);
}

export async function createTeam({ name, branch = '', description = '', leadId = '', collabMode = true, sharedInbox = true, sharedStudents = true }) {
  const cleanName = String(name || '').trim();
  if (!cleanName) throw new Error('Team name is required.');
  if (!Array.isArray(state.teams)) state.teams = [];
  const team = {
    id: makeId('team'),
    name: cleanName,
    branch: String(branch || '').trim(),
    description: String(description || '').trim(),
    leadId: leadId || '',
    collabMode: collabMode !== false,
    sharedInbox: sharedInbox !== false,
    sharedStudents: sharedStudents !== false,
    createdAt: new Date().toISOString(),
    notes: [],
  };
  state.teams.push(team);
  await persist();
  return hydrateTeam(team);
}

export async function updateTeam(teamId, patch = {}) {
  const team = findTeam(teamId);
  if (!team) throw new Error('Team not found.');
  if (patch.name !== undefined) {
    const clean = String(patch.name).trim();
    if (!clean) throw new Error('Team name cannot be empty.');
    team.name = clean;
  }
  if (patch.branch !== undefined) team.branch = String(patch.branch).trim();
  if (patch.description !== undefined) team.description = String(patch.description).trim();
  if (patch.leadId !== undefined) team.leadId = String(patch.leadId || '');
  if (patch.collabMode !== undefined) team.collabMode = Boolean(patch.collabMode);
  if (patch.sharedInbox !== undefined) team.sharedInbox = Boolean(patch.sharedInbox);
  if (patch.sharedStudents !== undefined) team.sharedStudents = Boolean(patch.sharedStudents);
  await persist();
  return hydrateTeam(team);
}

export async function deleteTeam(teamId) {
  const team = findTeam(teamId);
  if (!team) throw new Error('Team not found.');
  if ((state.teams || []).length <= 1) {
    throw new Error('Keep at least one active team workspace.');
  }
  state.teams = state.teams.filter((t) => t.id !== teamId);
  const fallbackId = state.teams[0]?.id || '';
  for (const u of state.users || []) {
    if (u.teamId === teamId) u.teamId = fallbackId;
  }
  await persist();
  return true;
}

export async function assignUserToTeam(userId, teamId, teamRole = null) {
  const u = findUserById(userId);
  if (!u) throw new Error('Account not found.');
  if (teamId && !findTeam(teamId)) throw new Error('Team not found.');
  u.teamId = teamId || '';
  if (teamRole === 'lead' || teamRole === 'member') {
    u.teamRole = teamRole;
  }
  await persist();
  return publicUser(u);
}

export async function addTeamNote(teamId, authorUser, text, pinned = false) {
  const team = findTeam(teamId);
  if (!team) throw new Error('Team not found.');
  const clean = String(text || '').trim();
  if (!clean) throw new Error('Note text cannot be empty.');
  if (!Array.isArray(team.notes)) team.notes = [];
  const note = {
    id: makeId('tnote'),
    author: authorUser?.displayName || authorUser?.username || 'Admin',
    authorRole: normalizeRole(authorUser?.role || 'admin'),
    text: clean,
    pinned: Boolean(pinned),
    resolved: false,
    createdAt: new Date().toISOString(),
  };
  team.notes.unshift(note);
  if (team.notes.length > 80) team.notes = team.notes.slice(0, 80);
  await persist();
  return note;
}

export async function updateTeamNote(teamId, noteId, patch = {}) {
  const team = findTeam(teamId);
  if (!team) throw new Error('Team not found.');
  const note = (team.notes || []).find((n) => n.id === noteId);
  if (!note) throw new Error('Team note not found.');
  if (patch.pinned !== undefined) note.pinned = Boolean(patch.pinned);
  if (patch.resolved !== undefined) note.resolved = Boolean(patch.resolved);
  if (patch.text !== undefined && String(patch.text).trim()) note.text = String(patch.text).trim();
  await persist();
  return note;
}

export async function deleteTeamNote(teamId, noteId) {
  const team = findTeam(teamId);
  if (!team) throw new Error('Team not found.');
  team.notes = (team.notes || []).filter((n) => n.id !== noteId);
  await persist();
  return true;
}

export function listAuditLog(limit = 40) {
  return (state.auditLog || []).slice(0, limit);
}

export async function appendAuditLog(actorUsername, action, detail = '') {
  if (!Array.isArray(state.auditLog)) state.auditLog = [];
  const entry = {
    id: makeId('log'),
    actor: actorUsername || 'system',
    action: String(action || 'update'),
    detail: String(detail || ''),
    createdAt: new Date().toISOString(),
  };
  state.auditLog.unshift(entry);
  if (state.auditLog.length > 100) state.auditLog = state.auditLog.slice(0, 100);
  await persist();
  return entry;
}


