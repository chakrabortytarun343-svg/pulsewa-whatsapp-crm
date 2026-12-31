import http from 'node:http';
import path from 'node:path';
import express from 'express';
import { Server as SocketIOServer } from 'socket.io';
import {
  PIPELINE_STAGES,
  TAG_PALETTE,
  initStore,
  getMode,
  setMode,
  getSettings,
  updateSettings,
  getDataset,
  listConversations,
  getConversation,
  upsertConversation,
  appendMessage,
  updateConversationMeta,
  addNote,
  deleteNote,
  listTemplates,
  saveTemplate,
  incrementTemplateUsage,
  deleteTemplate,
  listCampaigns,
  recordCampaign,
  listAutoReplies,
  saveAutoReply,
  deleteAutoReply,
  matchAutoReply,
  recordAutoReplyHit,
  listUsers,
  findUserByUsername,
  findUserById,
  recordUserLogin,
  createUserAccount,
  updateUserAccount,
  deleteUserAccount,
  listTeams,
  findTeam,
  createTeam,
  updateTeam,
  deleteTeam,
  assignUserToTeam,
  addTeamNote,
  updateTeamNote,
  deleteTeamNote,
  listAuditLog,
  appendAuditLog,
  resetDemoData,
  formatPhoneFromJid,
} from './store.js';
import {
  verifyPassword,
  publicUser,
  createSession,
  getSession,
  revokeSession,
  revokeUserSessions,
  countActiveSessions,
  extractBearerToken,
} from './auth.js';
import { computeAnalytics } from './analytics.js';
import { WhatsAppManager, normalizeJid } from './whatsapp.js';
import {
  initTuitionStore,
  getTuitionSnapshot,
  getInstitute,
  updateInstitute,
  saveClassFee,
  deleteClassFee,
  findBatch,
  saveBatch,
  deleteBatch,
  findStudent,
  findReceipt,
  getStudentsForBatch,
  admitStudent,
  recordFeePayment,
  addMonthlyFeeDue,
  updateStudent,
  deleteStudent,
  createExam,
  updateExam,
  recordExamAlertSent,
  deleteExam,
} from './tuition.js';
import { generateReceiptPdf, generateStudentsRosterPdf } from './pdf.js';

const PORT = Number(process.env.PORT || 3030);
const PUBLIC_DIR = path.resolve(process.cwd(), 'public');

const app = express();
app.disable('x-powered-by');
const server = http.createServer(app);
const io = new SocketIOServer(server, {
  cors: {
    origin: (origin, cb) => {
      // Allow same-origin / CLI requests (no Origin header) and localhost loopback
      if (!origin) return cb(null, true);
      try {
        const u = new URL(origin);
        if (u.hostname === 'localhost' || u.hostname === '127.0.0.1' || u.hostname === '::1') {
          return cb(null, true);
        }
      } catch {}
      return cb(new Error('Origin not allowed by CORS policy'));
    },
    credentials: true,
  },
});

app.use((_req, res, next) => {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'SAMEORIGIN');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('Cross-Origin-Resource-Policy', 'same-origin');
  res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');
  res.setHeader(
    'Content-Security-Policy',
    "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self' data: blob:; connect-src 'self' ws: wss:; frame-ancestors 'self'; object-src 'none'; base-uri 'self'"
  );
  next();
});
app.use(express.json({ limit: '2mb' }));
app.use(express.static(PUBLIC_DIR));

const wa = new WhatsAppManager((event, payload) => {
  io.emit(event, payload);
});

function renderTemplate(body, contact, settings) {
  return String(body || '')
    .replaceAll('{{name}}', (contact?.name || 'there').split(' ')[0])
    .replaceAll('{{full_name}}', contact?.name || 'there')
    .replaceAll('{{company}}', contact?.company || 'your team')
    .replaceAll('{{phone}}', contact?.phone || '')
    .replaceAll('{{agent}}', contact?.owner || settings.defaultAgent || 'Team')
    .replaceAll('{{link}}', settings.defaultShareLink || '');
}

function toWaLink(phoneOrJid, text) {
  const digits = String(phoneOrJid || '').split('@')[0].replace(/\D/g, '');
  const normalized = digits.length === 10 ? `91${digits}` : digits;
  return `https://wa.me/${normalized}?text=${encodeURIComponent(text)}`;
}

function csvCell(value) {
  let str = String(value ?? '');
  if (/^[=+\-@\t\r]/.test(str)) {
    str = `'${str}`;
  }
  if (/[",\n\r]/.test(str)) {
    return `"${str.replaceAll('"', '""')}"`;
  }
  return str;
}

function attachAuth(req, _res, next) {
  const token = extractBearerToken(req);
  const sess = getSession(token);
  if (sess) {
    const user = findUserById(sess.userId);
    if (user && user.active !== false) {
      req.authToken = token;
      req.authSession = sess;
      req.user = publicUser(user);
    }
  }
  next();
}

function requireAuth(req, res, next) {
  if (!req.user) {
    return res.status(401).json({ error: 'Authentication required. Please sign in.' });
  }
  next();
}

function requireDev(req, res, next) {
  if (!req.user) {
    return res.status(401).json({ error: 'Developer sign-in required.' });
  }
  if (req.user.role !== 'dev') {
    return res.status(403).json({ error: 'Developer account required for this action.' });
  }
  next();
}

function requireAdminOrDev(req, res, next) {
  if (!req.user) {
    return res.status(401).json({ error: 'Sign-in required.' });
  }
  if (req.user.role !== 'dev' && req.user.role !== 'admin') {
    return res.status(403).json({ error: 'Admin or Developer account required for team management.' });
  }
  next();
}

function requirePermission(permKey, label) {
  return (req, res, next) => {
    if (!req.user) return res.status(401).json({ error: 'Authentication required.' });
    if (req.user.role === 'dev' || req.user.role === 'admin') return next();
    if (!req.user.permissions?.[permKey]) {
      return res.status(403).json({ error: `Permission denied: "${label}" is disabled for your account by a developer.` });
    }
    next();
  };
}

// Lightweight login brute-force protection
const loginAttempts = new Map();
const MAX_LOGIN_FAILS = 5;
const LOGIN_LOCK_MS = 60 * 1000;

function loginKey(req, username) {
  return `${req.ip || 'local'}::${String(username || '').toLowerCase()}`;
}

function checkLoginLock(key) {
  const rec = loginAttempts.get(key);
  if (!rec) return 0;
  if (rec.lockedUntil && Date.now() < rec.lockedUntil) {
    return Math.ceil((rec.lockedUntil - Date.now()) / 1000);
  }
  if (rec.lockedUntil && Date.now() >= rec.lockedUntil) {
    loginAttempts.delete(key);
  }
  return 0;
}

function recordLoginFail(key) {
  const rec = loginAttempts.get(key) || { fails: 0, lockedUntil: 0 };
  rec.fails += 1;
  if (rec.fails >= MAX_LOGIN_FAILS) {
    rec.lockedUntil = Date.now() + LOGIN_LOCK_MS;
    rec.fails = 0;
  }
  loginAttempts.set(key, rec);
}

app.use(attachAuth);

// Public Auth Endpoints
app.post('/api/auth/login', async (req, res) => {
  const username = String(req.body?.username || '').trim().toLowerCase();
  const password = String(req.body?.password || '');
  const key = loginKey(req, username);
  const waitSec = checkLoginLock(key);
  if (waitSec > 0) {
    return res.status(429).json({ error: `Too many failed attempts. Try again in ${waitSec}s.` });
  }
  const user = findUserByUsername(username);
  if (!user || !verifyPassword(password, user.salt, user.passwordHash)) {
    recordLoginFail(key);
    return res.status(401).json({ error: 'Invalid username or password.' });
  }
  if (user.active === false) {
    return res.status(403).json({ error: 'This account has been suspended by a developer.' });
  }
  loginAttempts.delete(key);
  const updated = await recordUserLogin(user.id);
  const token = createSession(user.id, { loginPortal: 'user' });
  await appendAuditLog(user.username, 'login', `Signed in (${updated.role})`);
  res.json({ token, user: updated, impersonatedBy: null });
});

app.post('/api/auth/dev-login', async (req, res) => {
  const username = String(req.body?.username || '').trim().toLowerCase();
  const password = String(req.body?.password || '');
  const key = loginKey(req, username);
  const waitSec = checkLoginLock(key);
  if (waitSec > 0) {
    return res.status(429).json({ error: `Too many failed attempts. Try again in ${waitSec}s.` });
  }
  const user = findUserByUsername(username);
  if (!user || !verifyPassword(password, user.salt, user.passwordHash)) {
    recordLoginFail(key);
    return res.status(401).json({ error: 'Invalid developer credentials.' });
  }
  if (user.role !== 'dev') {
    return res.status(403).json({ error: 'Only Developer accounts can use Developer Login. Admins & teachers should use Account Login.' });
  }
  if (user.active === false) {
    return res.status(403).json({ error: 'This developer account is suspended.' });
  }
  loginAttempts.delete(key);
  const updated = await recordUserLogin(user.id);
  const token = createSession(user.id, { loginPortal: 'dev' });
  await appendAuditLog(user.username, 'dev_login', 'Signed in via Developer Login');
  res.json({ token, user: updated, impersonatedBy: null });
});

app.get('/api/auth/me', requireAuth, (req, res) => {
  const impersonator = req.authSession?.impersonatedBy ? publicUser(findUserById(req.authSession.impersonatedBy)) : null;
  res.json({
    user: req.user,
    impersonatedBy: impersonator,
    loginPortal: req.authSession?.loginPortal || 'user',
  });
});

app.post('/api/auth/profile', requireAuth, async (req, res) => {
  try {
    const raw = findUserById(req.user.id);
    if (!raw) return res.status(404).json({ error: 'Account not found.' });
    const patch = {};
    if (req.body?.displayName !== undefined) {
      patch.displayName = String(req.body.displayName).trim();
    }
    if (req.body?.address !== undefined) {
      patch.address = String(req.body.address || '').trim();
    }
    if (req.body?.signatureDataUrl !== undefined) {
      patch.signatureDataUrl = req.body.signatureDataUrl;
    }
    const newPassword = String(req.body?.newPassword || '');
    if (newPassword) {
      const currentPassword = String(req.body?.currentPassword || '');
      if (!verifyPassword(currentPassword, raw.salt, raw.passwordHash)) {
        return res.status(400).json({ error: 'Current password is incorrect.' });
      }
      if (newPassword.length < 4) {
        return res.status(400).json({ error: 'New password must be at least 4 characters.' });
      }
      patch.password = newPassword;
    }
    const updated = await updateUserAccount(raw.id, patch, req.user.id);
    const changes = [];
    if (newPassword) changes.push('password');
    if (req.body?.signatureDataUrl !== undefined) changes.push(updated.hasSignature ? 'signature uploaded' : 'signature removed');
    if (req.body?.address !== undefined) changes.push('address');
    if (req.body?.displayName !== undefined) changes.push('profile');
    await appendAuditLog(updated.username, 'profile_updated', `Updated ${changes.join(', ') || 'profile'}`);
    res.json({ user: updated });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/auth/logout', async (req, res) => {
  if (req.authToken) revokeSession(req.authToken);
  if (req.user) await appendAuditLog(req.user.username, 'logout', 'Signed out');
  res.json({ ok: true });
});

app.post('/api/auth/return-dev', requireAuth, async (req, res) => {
  const devId = req.authSession?.impersonatedBy;
  if (!devId) return res.status(400).json({ error: 'Not currently inspecting another account.' });
  const devUser = findUserById(devId);
  if (!devUser || devUser.role !== 'dev' || devUser.active === false) {
    return res.status(403).json({ error: 'Original developer account is unavailable.' });
  }
  revokeSession(req.authToken);
  const token = createSession(devUser.id, { loginPortal: 'dev' });
  await appendAuditLog(devUser.username, 'dev_return', `Returned from inspecting ${req.user.username}`);
  res.json({ token, user: publicUser(devUser), impersonatedBy: null });
});

// Developer Account & Role Management Endpoints
app.get('/api/dev/users', requireDev, (_req, res) => {
  const settings = getSettings();
  res.json({
    items: listUsers(),
    teams: listTeams(null),
    teamCollabEnabled: settings.teamCollabEnabled !== false,
    activeSessions: countActiveSessions(),
    auditLog: listAuditLog(50),
  });
});

app.patch('/api/dev/settings', requireDev, async (req, res) => {
  const patch = {};
  if (req.body?.teamCollabEnabled !== undefined) {
    patch.teamCollabEnabled = Boolean(req.body.teamCollabEnabled);
  }
  const updated = await updateSettings(patch);
  await appendAuditLog(req.user.username, 'settings_updated', `Admin Team Collaboration ${updated.teamCollabEnabled ? 'enabled' : 'disabled'}`);
  res.json({ teamCollabEnabled: updated.teamCollabEnabled !== false, settings: updated });
});

app.post('/api/dev/users', requireDev, async (req, res) => {
  try {
    const created = await createUserAccount(req.body || {});
    await appendAuditLog(req.user.username, 'account_created', `Created ${created.role.toUpperCase()} account "${created.username}"`);
    res.status(201).json(created);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.patch('/api/dev/users/:id', requireDev, async (req, res) => {
  try {
    const before = findUserById(req.params.id);
    const oldUsername = before?.username || '';
    const updated = await updateUserAccount(req.params.id, req.body || {}, req.user.id);
    let nextToken = null;
    if (req.body?.active === false || req.body?.password) {
      revokeUserSessions(updated.id);
      // Keep the developer signed in when updating their own password
      if (updated.id === req.user.id && updated.active !== false) {
        nextToken = createSession(updated.id, { loginPortal: req.authSession?.loginPortal || 'dev' });
      }
    }
    const details = [];
    if (req.body?.username && oldUsername && oldUsername !== updated.username) {
      details.push(`username @${oldUsername} -> @${updated.username}`);
    }
    if (req.body?.password) details.push('password changed');
    if (req.body?.active !== undefined) details.push(updated.active ? 'activated' : 'suspended');
    if (req.body?.role) details.push(`role=${updated.role.toUpperCase()}`);
    if (req.body?.teamId !== undefined) details.push(`team=${findTeam(updated.teamId)?.name || 'none'}`);
    if (req.body?.permissions) details.push('permissions updated');
    if (req.body?.displayName) details.push('renamed');
    if (req.body?.address !== undefined) details.push('address updated');
    await appendAuditLog(req.user.username, 'account_updated', `${updated.username}: ${details.join(', ') || 'modified'}`);
    res.json(nextToken ? { ...updated, newToken: nextToken } : updated);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/dev/users/:id/role', requireDev, async (req, res) => {
  try {
    const targetRole = String(req.body?.role || '').trim().toLowerCase();
    if (!['user', 'admin', 'dev'].includes(targetRole)) {
      return res.status(400).json({ error: 'Role must be user, admin, or dev.' });
    }
    const before = findUserById(req.params.id);
    const updated = await updateUserAccount(req.params.id, { role: targetRole }, req.user.id);
    await appendAuditLog(
      req.user.username,
      'role_changed',
      `${updated.username}: ${(before?.role || 'user').toUpperCase()} -> ${updated.role.toUpperCase()}`
    );
    res.json(updated);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/dev/users/:id', requireDev, async (req, res) => {
  try {
    const target = findUserById(req.params.id);
    await deleteUserAccount(req.params.id, req.user.id);
    revokeUserSessions(req.params.id);
    await appendAuditLog(req.user.username, 'account_deleted', `Deleted account "${target?.username || req.params.id}"`);
    res.json({ ok: true });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/dev/users/:id/impersonate', requireDev, async (req, res) => {
  const target = findUserById(req.params.id);
  if (!target) return res.status(404).json({ error: 'Account not found.' });
  if (target.active === false) return res.status(400).json({ error: 'Activate this account before opening it.' });
  const token = createSession(target.id, { impersonatedBy: req.user.id, loginPortal: 'impersonated' });
  await appendAuditLog(req.user.username, 'impersonate', `Opened workspace as "${target.username}" (${target.role})`);
  res.json({ token, user: publicUser(target), impersonatedBy: req.user });
});

// Team Workspace & Admin Collaboration Endpoints
app.get('/api/teams', requireAuth, (req, res) => {
  const settings = getSettings();
  res.json({
    items: listTeams(req.user),
    teamCollabEnabled: settings.teamCollabEnabled !== false,
    directory: req.user.role === 'dev' || req.user.role === 'admin'
      ? listUsers().map((u) => ({ id: u.id, username: u.username, displayName: u.displayName, role: u.role, teamId: u.teamId, active: u.active }))
      : [],
  });
});

app.post('/api/teams', requireAdminOrDev, async (req, res) => {
  try {
    const team = await createTeam({ ...(req.body || {}), leadId: req.body?.leadId || req.user.id });
    if (req.user.role === 'admin' && !req.user.teamId) {
      await assignUserToTeam(req.user.id, team.id, 'lead');
    }
    await appendAuditLog(req.user.username, 'team_created', `Created team "${team.name}"`);
    res.status(201).json(team);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.patch('/api/teams/:id', requireAdminOrDev, async (req, res) => {
  try {
    if (req.user.role === 'admin' && req.user.teamId && req.user.teamId !== req.params.id) {
      return res.status(403).json({ error: 'Admins can only edit their assigned team.' });
    }
    const updated = await updateTeam(req.params.id, req.body || {});
    await appendAuditLog(req.user.username, 'team_updated', `Updated team "${updated.name}" (collab=${updated.collabMode ? 'ON' : 'OFF'})`);
    res.json(updated);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/teams/:id', requireDev, async (req, res) => {
  try {
    const existing = findTeam(req.params.id);
    await deleteTeam(req.params.id);
    await appendAuditLog(req.user.username, 'team_deleted', `Deleted team "${existing?.name || req.params.id}"`);
    res.json({ ok: true });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/teams/:id/members', requireAdminOrDev, async (req, res) => {
  try {
    const targetId = String(req.body?.userId || '').trim();
    const target = findUserById(targetId);
    if (!target) return res.status(404).json({ error: 'Account not found.' });
    if (req.user.role === 'admin' && target.role === 'dev') {
      return res.status(403).json({ error: 'Admins cannot reassign Developer accounts.' });
    }
    if (req.user.role === 'admin' && req.user.teamId && req.user.teamId !== req.params.id) {
      return res.status(403).json({ error: 'Admins can only manage members of their own team.' });
    }
    const teamRole = req.body?.teamRole === 'lead' ? 'lead' : 'member';
    const updatedUser = await assignUserToTeam(targetId, req.params.id, teamRole);
    const team = findTeam(req.params.id);
    await appendAuditLog(req.user.username, 'team_member_added', `Added "${updatedUser.username}" to "${team?.name || req.params.id}"`);
    res.json({ user: updatedUser, teams: listTeams(req.user) });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/teams/:id/members/:userId', requireAdminOrDev, async (req, res) => {
  try {
    const target = findUserById(req.params.userId);
    if (!target) return res.status(404).json({ error: 'Account not found.' });
    if (req.user.role === 'admin' && target.role === 'dev') {
      return res.status(403).json({ error: 'Admins cannot remove Developer accounts.' });
    }
    if (req.user.role === 'admin' && req.user.teamId && req.user.teamId !== req.params.id) {
      return res.status(403).json({ error: 'Admins can only manage members of their own team.' });
    }
    await assignUserToTeam(req.params.userId, '', 'member');
    await appendAuditLog(req.user.username, 'team_member_removed', `Removed "${target.username}" from team`);
    res.json({ ok: true, teams: listTeams(req.user) });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/teams/:id/notes', requireAdminOrDev, async (req, res) => {
  try {
    if (req.user.role === 'admin' && req.user.teamId && req.user.teamId !== req.params.id) {
      return res.status(403).json({ error: 'Admins can only post notes inside their own team.' });
    }
    const note = await addTeamNote(req.params.id, req.user, req.body?.text, req.body?.pinned);
    io.emit('team:note', { teamId: req.params.id, note });
    res.status(201).json(note);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.patch('/api/teams/:id/notes/:noteId', requireAdminOrDev, async (req, res) => {
  try {
    if (req.user.role === 'admin' && req.user.teamId && req.user.teamId !== req.params.id) {
      return res.status(403).json({ error: 'Admins can only update notes inside their own team.' });
    }
    const note = await updateTeamNote(req.params.id, req.params.noteId, req.body || {});
    res.json(note);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/teams/:id/notes/:noteId', requireAdminOrDev, async (req, res) => {
  try {
    if (req.user.role === 'admin' && req.user.teamId && req.user.teamId !== req.params.id) {
      return res.status(403).json({ error: 'Admins can only delete notes inside their own team.' });
    }
    await deleteTeamNote(req.params.id, req.params.noteId);
    res.json({ ok: true });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.get('/api/bootstrap', requireAuth, (req, res) => {
  const mode = getMode();
  const dataset = getDataset(mode);
  const campaigns = listCampaigns();
  const teams = listTeams(req.user);
  res.json({
    user: req.user,
    impersonatedBy: req.authSession?.impersonatedBy ? publicUser(findUserById(req.authSession.impersonatedBy)) : null,
    mode,
    settings: getSettings(),
    stages: PIPELINE_STAGES,
    tagPalette: TAG_PALETTE,
    waStatus: wa.getStatus(),
    analytics: computeAnalytics(dataset, campaigns, Number(req.query.range || 14)),
    templates: listTemplates(),
    campaigns,
    autoReplies: listAutoReplies(),
    teams,
    myTeam: teams.find((t) => t.id === req.user.teamId) || teams[0] || null,
  });
});

app.post('/api/mode', requireAuth, async (req, res) => {
  const next = await setMode(req.body?.mode);
  io.emit('crm:mode', { mode: next });
  res.json({ mode: next });
});

app.get('/api/settings', requireAuth, (_req, res) => {
  res.json(getSettings());
});

app.patch('/api/settings', requireAdminOrDev, async (req, res) => {
  const updated = await updateSettings(req.body || {});
  res.json(updated);
});

app.post('/api/demo/reset', requireAdminOrDev, async (_req, res) => {
  await resetDemoData();
  io.emit('crm:refresh', { mode: getMode(), source: 'reset' });
  res.json({ ok: true });
});

app.get('/api/analytics', requireAuth, (req, res) => {
  const mode = req.query.mode || getMode();
  const range = Number(req.query.range || 14);
  const data = computeAnalytics(getDataset(mode), listCampaigns(), range);
  res.json(data);
});

app.get('/api/conversations', requireAuth, (req, res) => {
  const mode = req.query.mode || getMode();
  const items = listConversations(req.query, mode);
  res.json({ mode, items });
});

app.post('/api/conversations', requireAuth, async (req, res) => {
  try {
    const mode = req.body?.mode || getMode();
    const rawPhone = req.body?.phone || '';
    const jid = normalizeJid(rawPhone);
    if (!jid) return res.status(400).json({ error: 'Please enter a valid phone number.' });

    const created = await upsertConversation(
      {
        id: jid,
        name: req.body?.name?.trim() || formatPhoneFromJid(jid),
        phone: formatPhoneFromJid(jid),
        company: req.body?.company?.trim() || '',
        email: req.body?.email?.trim() || '',
        stage: req.body?.stage || 'new',
        dealValue: Number(req.body?.dealValue || 0),
        owner: req.body?.owner || getSettings().defaultAgent,
        tags: Array.isArray(req.body?.tags) ? req.body.tags : [],
      },
      mode
    );
    io.emit('crm:refresh', { mode, source: 'new_contact' });
    res.status(201).json(created);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.get('/api/conversations/:id', requireAuth, (req, res) => {
  const mode = req.query.mode || getMode();
  const chat = getConversation(decodeURIComponent(req.params.id), mode);
  if (!chat) return res.status(404).json({ error: 'Conversation not found' });
  res.json(chat);
});

app.patch('/api/conversations/:id', requireAuth, async (req, res) => {
  const mode = req.body?.mode || getMode();
  const chatId = decodeURIComponent(req.params.id);
  const updated = await updateConversationMeta(chatId, req.body || {}, mode);
  if (!updated) return res.status(404).json({ error: 'Conversation not found' });
  io.emit('crm:chat_updated', { mode, chatId });
  res.json(updated);
});

app.post('/api/conversations/:id/messages', requireAuth, async (req, res) => {
  try {
    const mode = req.body?.mode || getMode();
    const chatId = decodeURIComponent(req.params.id);
    const text = String(req.body?.text || '').trim();
    if (!text) return res.status(400).json({ error: 'Message text cannot be empty.' });

    let msgId = `out_${Date.now()}`;
    let ts = new Date().toISOString();
    let status = 'delivered';
    let source = mode;

    if (mode === 'live') {
      const sent = await wa.sendText(chatId, text);
      msgId = sent.id;
      ts = sent.timestamp;
      status = 'sent';
      source = 'whatsapp_web';
    }

    const result = await appendMessage(
      chatId,
      {
        id: msgId,
        chatId,
        direction: 'out',
        fromMe: true,
        text,
        timestamp: ts,
        status,
        source,
      },
      mode
    );
    await updateConversationMeta(chatId, { unreadCount: 0 }, mode);

    if (req.body?.templateId) {
      await incrementTemplateUsage(req.body.templateId);
    }

    io.emit('wa:message', { mode, ...result });
    res.status(201).json(result);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/conversations/:id/notes', requireAuth, async (req, res) => {
  const mode = req.body?.mode || getMode();
  const chatId = decodeURIComponent(req.params.id);
  const text = String(req.body?.text || '').trim();
  if (!text) return res.status(400).json({ error: 'Note text is required.' });
  const note = await addNote(chatId, text, req.body?.author, mode);
  if (!note) return res.status(404).json({ error: 'Conversation not found' });
  res.status(201).json(note);
});

app.delete('/api/conversations/:id/notes/:noteId', requireAuth, async (req, res) => {
  const mode = req.query.mode || getMode();
  const chatId = decodeURIComponent(req.params.id);
  await deleteNote(chatId, req.params.noteId, mode);
  res.json({ ok: true });
});

app.get('/api/templates', requireAuth, (_req, res) => {
  res.json({ items: listTemplates() });
});

app.post('/api/templates', requireAuth, async (req, res) => {
  if (!req.body?.name || !req.body?.body) {
    return res.status(400).json({ error: 'Template name and message body are required.' });
  }
  const saved = await saveTemplate(req.body);
  res.status(201).json(saved);
});

app.delete('/api/templates/:id', requireAuth, async (req, res) => {
  await deleteTemplate(req.params.id);
  res.json({ ok: true });
});

app.get('/api/campaigns', requireAuth, (_req, res) => {
  res.json({ items: listCampaigns() });
});

app.post('/api/campaigns/send', requirePermission('canBroadcast', 'Share / Broadcast'), async (req, res) => {
  try {
    const mode = req.body?.mode || getMode();
    const method = req.body?.method === 'wa_link' ? 'wa_link' : 'whatsapp_web';
    const recipientIds = Array.isArray(req.body?.recipientIds) ? req.body.recipientIds : [];
    const customBody = String(req.body?.body || '').trim();
    const campaignName = String(req.body?.name || 'Quick WhatsApp Share').trim();
    const templateId = req.body?.templateId || null;
    const templateName = req.body?.templateName || 'Custom Message';
    const segment = req.body?.segment || `${recipientIds.length} selected contacts`;
    const shareLink = req.body?.shareLink || getSettings().defaultShareLink;

    if (!recipientIds.length) return res.status(400).json({ error: 'Select at least one recipient.' });
    if (!customBody) return res.status(400).json({ error: 'Message content cannot be empty.' });

    const effectiveSettings = { ...getSettings(), defaultShareLink: shareLink };
    const results = [];
    let sentCount = 0;
    let failedCount = 0;

    if (method === 'whatsapp_web' && mode === 'live' && wa.getStatus().state !== 'connected') {
      return res.status(400).json({
        error: 'Connect WhatsApp Web first, or switch delivery mode to "wa.me Share Links".',
      });
    }

    const delayMs = Math.max(0, Math.min(10000, Number(req.body?.delayMs ?? effectiveSettings.safeDelayMs ?? 1500)));

    for (let i = 0; i < recipientIds.length; i++) {
      const chatId = recipientIds[i];
      const chat = getConversation(chatId, mode);
      if (!chat) {
        failedCount += 1;
        results.push({ chatId, ok: false, error: 'Contact not found' });
        continue;
      }
      const rendered = renderTemplate(customBody, chat, effectiveSettings);
      const waLink = toWaLink(chat.phone || chat.id, rendered);

      if (method === 'wa_link') {
        sentCount += 1;
        results.push({
          chatId,
          name: chat.name,
          phone: chat.phone,
          ok: true,
          message: rendered,
          waLink,
        });
      } else {
        try {
          if (mode === 'live') {
            if (i > 0 && delayMs > 0) {
              await new Promise((r) => setTimeout(r, delayMs));
            }
            const sent = await wa.sendText(chatId, rendered);
            await appendMessage(
              chatId,
              {
                id: sent.id,
                chatId,
                direction: 'out',
                fromMe: true,
                text: rendered,
                timestamp: sent.timestamp,
                status: 'sent',
                source: 'campaign',
              },
              mode
            );
          } else {
            await appendMessage(
              chatId,
              {
                id: `cmp_msg_${Date.now()}_${i}`,
                chatId,
                direction: 'out',
                fromMe: true,
                text: rendered,
                timestamp: new Date().toISOString(),
                status: 'delivered',
                source: 'campaign_demo',
              },
              mode
            );
          }
          sentCount += 1;
          results.push({ chatId, name: chat.name, phone: chat.phone, ok: true, message: rendered, waLink });
        } catch (err) {
          failedCount += 1;
          results.push({ chatId, name: chat.name, phone: chat.phone, ok: false, error: err.message, waLink });
        }
      }
    }

    if (templateId) await incrementTemplateUsage(templateId);

    const campaign = await recordCampaign({
      name: campaignName,
      templateId,
      templateName,
      segment,
      mode,
      method,
      totalRecipients: recipientIds.length,
      sentCount,
      failedCount,
      repliesCount: 0,
    });

    io.emit('crm:refresh', { mode, source: 'campaign' });
    res.status(201).json({ campaign, results });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// Auto-reply rules endpoints
app.get('/api/auto-replies', requireAuth, (_req, res) => {
  res.json({
    enabled: Boolean(getSettings().autoReplyEnabled),
    delayMs: Number(getSettings().autoReplyDelayMs ?? 1200),
    items: listAutoReplies(),
  });
});

app.post('/api/auto-replies', requirePermission('canManageAutoReplies', 'Manage Auto-Replies'), async (req, res) => {
  const matchType = req.body?.matchType || 'contains';
  if (!String(req.body?.reply || '').trim()) {
    return res.status(400).json({ error: 'Auto-reply message cannot be empty.' });
  }
  if (matchType !== 'any' && !String(req.body?.keyword || '').trim()) {
    return res.status(400).json({ error: 'Enter at least one trigger keyword (or choose "Any incoming message").' });
  }
  const saved = await saveAutoReply(req.body || {});
  io.emit('crm:auto_replies_updated', { items: listAutoReplies() });
  res.status(201).json(saved);
});

app.patch('/api/auto-replies/:id', requirePermission('canManageAutoReplies', 'Manage Auto-Replies'), async (req, res) => {
  const saved = await saveAutoReply({ ...(req.body || {}), id: req.params.id });
  io.emit('crm:auto_replies_updated', { items: listAutoReplies() });
  res.json(saved);
});

app.delete('/api/auto-replies/:id', requirePermission('canManageAutoReplies', 'Manage Auto-Replies'), async (req, res) => {
  await deleteAutoReply(req.params.id);
  io.emit('crm:auto_replies_updated', { items: listAutoReplies() });
  res.json({ ok: true });
});

app.post('/api/auto-replies/test', requireAuth, async (req, res) => {
  const text = String(req.body?.text || '').trim();
  const isGroup = Boolean(req.body?.isGroup);
  const simulate = Boolean(req.body?.simulate);
  const chatId = req.body?.chatId || null;
  if (!text) return res.status(400).json({ error: 'Enter a sample incoming message to test.' });

  const matched = matchAutoReply(text, isGroup);
  if (!matched) {
    return res.json({ matched: null, replyText: null });
  }
  const settings = getSettings();
  const mode = getMode();
  const contact = (chatId && getConversation(chatId, mode)) || { name: 'Student Parent', company: '', owner: settings.defaultAgent || req.user.displayName };
  const replyText = renderTemplate(matched.reply, contact, settings);

  if (simulate && chatId && mode === 'demo') {
    const inRes = await appendMessage(
      chatId,
      { id: `sim_in_${Date.now()}`, chatId, direction: 'in', fromMe: false, text, timestamp: new Date().toISOString(), status: 'received', source: 'demo_sim' },
      'demo',
      { incrementUnread: false }
    );
    const outRes = await appendMessage(
      chatId,
      { id: `sim_out_${Date.now()}`, chatId, direction: 'out', fromMe: true, text: replyText, timestamp: new Date(Date.now() + 800).toISOString(), status: 'delivered', source: 'auto_reply' },
      'demo'
    );
    const updatedRule = await recordAutoReplyHit(matched.id);
    io.emit('wa:message', { mode: 'demo', ...inRes });
    io.emit('wa:message', { mode: 'demo', ...outRes });
    io.emit('crm:auto_reply', { mode: 'demo', rule: updatedRule, chatId, replyText });
    return res.json({ matched: updatedRule, replyText, simulated: true });
  }

  res.json({ matched, replyText, simulated: false });
});

// WhatsApp Web login & session endpoints
app.get('/api/wa/status', requireAuth, (_req, res) => {
  res.json(wa.getStatus());
});

app.post('/api/wa/connect', requirePermission('canConnectWA', 'WhatsApp Web QR Login'), async (_req, res) => {
  const status = await wa.connect();
  res.json(status);
});

app.post('/api/wa/disconnect', requirePermission('canConnectWA', 'WhatsApp Web QR Login'), async (_req, res) => {
  const status = await wa.disconnect();
  res.json(status);
});

app.post('/api/wa/logout', requirePermission('canConnectWA', 'WhatsApp Web QR Login'), async (_req, res) => {
  const status = await wa.logout();
  res.json(status);
});

// Quick exports
app.get('/api/export/analytics.csv', requirePermission('canExport', 'Export Reports'), (req, res) => {
  const mode = req.query.mode || getMode();
  const range = Number(req.query.range || 14);
  const data = computeAnalytics(getDataset(mode), listCampaigns(), range);
  const lines = [
    ['Date', 'Inbound Messages', 'Outbound Messages', 'Total Messages'].map(csvCell).join(','),
    ...data.dailySeries.map((r) => [r.date, r.inbound, r.outbound, r.total].map(csvCell).join(',')),
    '',
    ['Metric', 'Value'].map(csvCell).join(','),
    ['Total Conversations', data.kpis.totalConversations].map(csvCell).join(','),
    ['Unread Conversations', data.kpis.unreadConversations].map(csvCell).join(','),
    ['Needs Reply', data.kpis.needsReplyCount].map(csvCell).join(','),
    ['Avg First Response (min)', data.kpis.avgFirstResponseMin].map(csvCell).join(','),
    ['Reply Rate (%)', data.kpis.replyRate].map(csvCell).join(','),
    ['Open Pipeline Value (INR)', data.kpis.pipelineValue].map(csvCell).join(','),
    ['Won Revenue (INR)', data.kpis.wonValue].map(csvCell).join(','),
  ];
  res.setHeader('Content-Type', 'text/csv; charset=utf-8');
  res.setHeader('Content-Disposition', `attachment; filename="whatsapp-crm-analytics-${mode}-${range}d.csv"`);
  res.send(lines.join('\n'));
});

app.get('/api/export/conversations.json', requirePermission('canExport', 'Export Reports'), (req, res) => {
  const mode = req.query.mode || getMode();
  const dataset = getDataset(mode);
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('Content-Disposition', `attachment; filename="whatsapp-crm-conversations-${mode}.json"`);
  res.send(JSON.stringify({ mode, exportedAt: new Date().toISOString(), chats: Object.values(dataset.chats) }, null, 2));
});

// ===== Tuition Teachers CRM Endpoints =====
app.get('/api/tuition', requireAuth, (_req, res) => {
  res.json(getTuitionSnapshot());
});

app.patch('/api/tuition/institute', requireAdminOrDev, async (req, res) => {
  const updated = await updateInstitute(req.body || {});
  res.json(updated);
});

// Class-wise Tuition Fee & Subject CRUD
app.get('/api/tuition/class-fees', requireAuth, (_req, res) => {
  res.json({ items: getTuitionSnapshot().classFees || [] });
});

app.post('/api/tuition/class-fees', requireAuth, async (req, res) => {
  try {
    const saved = await saveClassFee(req.body || {}, req.user);
    io.emit('crm:tuition_refresh', {});
    res.status(201).json(saved);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/tuition/class-fees/:id', requireAuth, async (req, res) => {
  await deleteClassFee(req.params.id);
  io.emit('crm:tuition_refresh', {});
  res.json({ ok: true });
});

app.post('/api/tuition/batches', requireAuth, async (req, res) => {
  if (!String(req.body?.name || '').trim()) {
    return res.status(400).json({ error: 'Batch name is required.' });
  }
  const saved = await saveBatch(req.body || {});
  io.emit('crm:tuition_refresh', {});
  res.status(201).json(saved);
});

app.delete('/api/tuition/batches/:id', requireAdminOrDev, async (req, res) => {
  await deleteBatch(req.params.id);
  io.emit('crm:tuition_refresh', {});
  res.json({ ok: true });
});

app.post('/api/tuition/students/admit', requireAuth, async (req, res) => {
  try {
    const result = await admitStudent(req.body || {}, req.user);
    const inst = getInstitute();
    const { student, receipt, batch } = result;
    const issuerLabel = receipt.issuedByName || inst.name || req.user.displayName || 'Tuition Classes';
    const jid = normalizeJid(student.parentPhone);
    if (jid) {
      await upsertConversation(
        {
          id: jid,
          name: `${student.studentName} (${student.parentName || 'Parent'})`,
          phone: student.parentPhone,
          company: batch?.name || student.className || 'Tuition Student',
          stage: student.feesDue > 0 ? 'followup' : 'won',
          dealValue: student.monthlyFee,
          tags: ['Tuition', student.feesDue > 0 ? 'Fees Due' : 'Admitted'],
        },
        getMode()
      );
    }

    const receiptMsg = [
      `Admission Confirmed - ${issuerLabel}`,
      receipt.issuedByAddress ? receipt.issuedByAddress : null,
      `Student: ${student.studentName} (${student.rollNo})`,
      `Class / Batch: ${student.batchName}`,
      student.subject ? `Subject: ${student.subject}` : null,
      batch?.schedule ? `Schedule: ${batch.schedule}` : null,
      `Receipt No: ${receipt.receiptNo}`,
      `Total Fee: Rs. ${receipt.totalFee.toLocaleString('en-IN')}`,
      `Paid: Rs. ${receipt.amountPaid.toLocaleString('en-IN')} (${receipt.paymentMode})`,
      `Balance Due: Rs. ${receipt.balanceDue.toLocaleString('en-IN')}`,
      batch?.groupLink ? `\nJoin your batch WhatsApp group:\n${batch.groupLink}` : null,
      `\nWelcome to ${issuerLabel}!`,
    ].filter(Boolean).join('\n');

    const waLink = toWaLink(student.parentPhone, receiptMsg);
    io.emit('crm:tuition_refresh', {});
    io.emit('crm:refresh', { mode: getMode(), source: 'admission' });
    res.status(201).json({
      student,
      receipt,
      batch,
      receiptMessage: receiptMsg,
      waLink,
      pdfUrl: `/api/tuition/receipts/${encodeURIComponent(receipt.id)}/pdf`,
    });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/tuition/students/:id/pay', requireAuth, async (req, res) => {
  try {
    const result = await recordFeePayment(req.params.id, req.body || {}, req.user);
    const inst = getInstitute();
    const { student, receipt } = result;
    const issuerLabel = receipt.issuedByName || inst.name || req.user.displayName || 'Tuition Classes';
    const msg = [
      `Fee Receipt - ${issuerLabel}`,
      receipt.issuedByAddress ? receipt.issuedByAddress : null,
      `Receipt No: ${receipt.receiptNo}`,
      `Student: ${student.studentName} (${student.rollNo})`,
      `Class / Batch: ${student.batchName}`,
      `Amount Paid: Rs. ${receipt.amountPaid.toLocaleString('en-IN')} (${receipt.paymentMode})`,
      `Remaining Balance: Rs. ${receipt.balanceDue.toLocaleString('en-IN')}`,
      `Thank you!`,
    ].filter(Boolean).join('\n');
    io.emit('crm:tuition_refresh', {});
    res.status(201).json({
      student,
      receipt,
      waLink: toWaLink(student.parentPhone, msg),
      pdfUrl: `/api/tuition/receipts/${encodeURIComponent(receipt.id)}/pdf`,
      receiptMessage: msg,
    });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/tuition/fees/add-cycle', requireAuth, async (req, res) => {
  const count = await addMonthlyFeeDue(req.body?.batchId || 'all');
  io.emit('crm:tuition_refresh', {});
  res.json({ updated: count });
});

app.patch('/api/tuition/students/:id', requireAuth, async (req, res) => {
  try {
    const updated = await updateStudent(req.params.id, req.body || {});
    io.emit('crm:tuition_refresh', {});
    res.json(updated);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/tuition/students/:id', requireAdminOrDev, async (req, res) => {
  await deleteStudent(req.params.id);
  io.emit('crm:tuition_refresh', {});
  res.json({ ok: true });
});

function safeFileSlug(val, fallback = 'document') {
  const clean = String(val || '').replace(/[^a-zA-Z0-9._-]/g, '_').slice(0, 64);
  return clean && !clean.startsWith('.') ? clean : fallback;
}

app.get('/api/tuition/receipts/:id/pdf', requireAuth, async (req, res) => {
  try {
    const receipt = findReceipt(decodeURIComponent(req.params.id));
    if (!receipt) return res.status(404).json({ error: 'Receipt not found.' });
    const buf = await generateReceiptPdf(getInstitute(), receipt);
    res.setHeader('Content-Type', 'application/pdf');
    res.setHeader('Content-Disposition', `inline; filename="${safeFileSlug(receipt.receiptNo, 'receipt')}.pdf"`);
    res.send(buf);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.get('/api/tuition/students/pdf', requireAuth, async (req, res) => {
  try {
    const batchId = String(req.query.batchId || 'all');
    const students = getStudentsForBatch(batchId);
    const batch = batchId !== 'all' ? findBatch(batchId) : null;
    const label = batch ? batch.name : 'All Batches';
    const buf = await generateStudentsRosterPdf(getInstitute(), students, label);
    res.setHeader('Content-Type', 'application/pdf');
    res.setHeader('Content-Disposition', `attachment; filename="students-roster-${safeFileSlug(batchId, 'all')}.pdf"`);
    res.send(buf);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.post('/api/tuition/exams', requireAuth, async (req, res) => {
  try {
    const ex = await createExam(req.body || {});
    io.emit('crm:tuition_refresh', {});
    res.status(201).json(ex);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.patch('/api/tuition/exams/:id', requireAuth, async (req, res) => {
  try {
    const updated = await updateExam(req.params.id, req.body || {});
    io.emit('crm:tuition_refresh', {});
    res.json(updated);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/tuition/exams/:id', requireAdminOrDev, async (req, res) => {
  await deleteExam(req.params.id);
  io.emit('crm:tuition_refresh', {});
  res.json({ ok: true });
});

app.post('/api/tuition/alerts/send', requireAuth, async (req, res) => {
  try {
    const type = req.body?.type || 'fee_due'; // fee_due | exam | group_link
    const method = req.body?.method === 'whatsapp_web' ? 'whatsapp_web' : 'wa_link';
    const batchId = req.body?.batchId || 'all';
    const studentId = req.body?.studentId || null;
    const examId = req.body?.examId || null;
    const inst = getInstitute();
    const snap = getTuitionSnapshot();

    const exam = examId ? snap.exams.find((e) => e.id === examId) : null;
    if (type === 'exam' && !exam) {
      return res.status(400).json({ error: 'Selected exam was not found.' });
    }

    let targets = [];
    if (studentId) {
      const s = findStudent(studentId);
      if (s) targets = [s];
    } else if (type === 'fee_due') {
      targets = getStudentsForBatch(batchId).filter((s) => Number(s.feesDue || 0) > 0);
    } else {
      targets = getStudentsForBatch(batchId);
    }

    if (!targets.length) {
      return res.status(400).json({ error: 'No matching students found for this alert.' });
    }

    if (method === 'whatsapp_web' && getMode() === 'live' && wa.getStatus().state !== 'connected') {
      return res.status(400).json({ error: 'Connect WhatsApp Web first, or use wa.me links.' });
    }

    const results = [];

    for (let i = 0; i < targets.length; i++) {
      const s = targets[i];
      const batch = findBatch(s.batchId);
      let msg = '';
      const brandLabel = inst.name || req.user.displayName || 'Tuition Classes';
      const teacherLabel = inst.teacherName || req.user.displayName || brandLabel;
      if (type === 'fee_due') {
        msg = `Fee Reminder - ${brandLabel}\n\nDear ${s.parentName || 'Parent'},\nTuition fee of Rs. ${Number(s.feesDue || 0).toLocaleString('en-IN')} is due for ${s.studentName} (${s.batchName}).\nDue Date: ${s.dueDate || 'Soon'}\n${inst.upiId ? `UPI ID: ${inst.upiId}\n` : ''}Kindly share the payment screenshot once paid.\nThank you, ${teacherLabel}`;
      } else if (type === 'exam') {
        msg = `Exam Alert - ${brandLabel}\n\nDear ${s.parentName || 'Parent'} / ${s.studentName},\nUpcoming Test: *${exam.title}*\nSubject: ${exam.subject || s.batchName}\nDate: ${exam.date}\nTime: ${exam.time}\n${exam.room ? `Room: ${exam.room}\n` : ''}Max Marks: ${exam.maxMarks}\nSyllabus: ${exam.syllabus || 'As taught in class'}\n\nPlease arrive 10 minutes early.\n- ${teacherLabel}`;
      } else {
        const gLink = batch?.groupLink || req.body?.customLink || '';
        if (!gLink) {
          results.push({ studentId: s.id, studentName: s.studentName, parentPhone: s.parentPhone, batchName: s.batchName, ok: false, error: 'No group link set for this batch', waLink: '', message: '' });
          continue;
        }
        msg = `WhatsApp Batch Group Invite - ${brandLabel}\n\nDear ${s.parentName || 'Parent'} / ${s.studentName},\nPlease join the official *${s.batchName}* WhatsApp group for class timings, notes & updates:\n${gLink}\n\nSchedule: ${batch?.schedule || 'As notified'}\n- ${teacherLabel}`;
      }

      const waLink = toWaLink(s.parentPhone, msg);
      let sentOk = true;
      let errMsg = '';
      if (method === 'whatsapp_web' && getMode() === 'live') {
        try {
          if (i > 0) await new Promise((r) => setTimeout(r, 1500));
          await wa.sendText(s.parentPhone, msg);
          await appendMessage(
            normalizeJid(s.parentPhone),
            {
              id: `tui_${Date.now()}_${i}`,
              chatId: normalizeJid(s.parentPhone),
              direction: 'out',
              fromMe: true,
              text: msg,
              timestamp: new Date().toISOString(),
              status: 'sent',
              source: `tuition_${type}`,
            },
            'live'
          );
        } catch (err) {
          sentOk = false;
          errMsg = err.message;
        }
      }
      results.push({ studentId: s.id, studentName: s.studentName, parentPhone: s.parentPhone, batchName: s.batchName, ok: sentOk, error: errMsg, waLink, message: msg });
    }

    if (type === 'exam' && exam) {
      await recordExamAlertSent(exam.id, results.filter((r) => r.ok).length);
      io.emit('crm:tuition_refresh', {});
    }

    res.json({ type, method, count: results.length, sentOk: results.filter((r) => r.ok).length, results });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.use((_req, res) => {
  res.sendFile(path.join(PUBLIC_DIR, 'index.html'));
});

io.use((socket, next) => {
  const token = String(socket.handshake?.auth?.token || socket.handshake?.query?.token || '').trim();
  const sess = getSession(token);
  if (sess) {
    const u = findUserById(sess.userId);
    if (u && u.active !== false) {
      socket.user = publicUser(u);
      return next();
    }
  }
  return next(new Error('unauthorized'));
});

io.on('connection', (socket) => {
  socket.emit('wa:status', wa.getStatus());
});

async function start() {
  await initStore();
  await initTuitionStore();
  await wa.initCheck();
  const HOST = process.env.HOST || '127.0.0.1';
  server.listen(PORT, HOST, () => {
    console.log(`PulseWA Sharing CRM running at http://${HOST === '0.0.0.0' ? 'localhost' : HOST}:${PORT}`);
  });
}

start().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
