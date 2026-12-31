import crypto from 'node:crypto';

export const ROLES = ['user', 'admin', 'dev'];

export function normalizeRole(role) {
  const r = String(role || '').trim().toLowerCase();
  if (r === 'dev' || r === 'developer') return 'dev';
  if (r === 'admin' || r === 'administrator') return 'admin';
  return 'user';
}

export const DEFAULT_USER_PERMISSIONS = {
  canManageAutoReplies: true,
  canBroadcast: true,
  canExport: true,
  canConnectWA: true,
  canManageTeam: false,
};

export const ADMIN_PERMISSIONS = {
  canManageAutoReplies: true,
  canBroadcast: true,
  canExport: true,
  canConnectWA: true,
  canManageTeam: true,
};

export const DEV_PERMISSIONS = {
  canManageAutoReplies: true,
  canBroadcast: true,
  canExport: true,
  canConnectWA: true,
  canManageTeam: true,
};

export function defaultPermissionsForRole(role) {
  const r = normalizeRole(role);
  if (r === 'dev') return { ...DEV_PERMISSIONS };
  if (r === 'admin') return { ...ADMIN_PERMISSIONS };
  return { ...DEFAULT_USER_PERMISSIONS };
}

export function hashPassword(password, existingSalt = null) {
  const salt = existingSalt || crypto.randomBytes(16).toString('hex');
  const hash = crypto.scryptSync(String(password), salt, 64).toString('hex');
  return { salt, hash };
}

export function verifyPassword(password, salt, expectedHash) {
  if (!password || !salt || !expectedHash) return false;
  const derived = crypto.scryptSync(String(password), salt, 64);
  const expected = Buffer.from(expectedHash, 'hex');
  if (derived.length !== expected.length) return false;
  return crypto.timingSafeEqual(derived, expected);
}

const ALLOWED_SIG_MIME = /^data:image\/(png|jpeg|jpg|webp);base64,([A-Za-z0-9+/=]+)$/;
const MAX_SIG_BYTES = 500 * 1024; // 500 KB decoded cap

export function validateSignatureDataUrl(raw) {
  if (raw === '' || raw === null || raw === undefined) return '';
  const str = String(raw).trim();
  if (!str) return '';
  const match = ALLOWED_SIG_MIME.exec(str);
  if (!match) {
    throw new Error('Signature must be a PNG, JPG, or WebP image.');
  }
  const buf = Buffer.from(match[2], 'base64');
  if (!buf.length || buf.length > MAX_SIG_BYTES) {
    throw new Error('Signature image must be smaller than 500 KB.');
  }
  const mime = match[1] === 'jpg' ? 'jpeg' : match[1];
  return `data:image/${mime};base64,${buf.toString('base64')}`;
}

export function publicUser(u) {
  if (!u) return null;
  const role = normalizeRole(u.role);
  const permissions = role === 'dev'
    ? { ...DEV_PERMISSIONS }
    : role === 'admin'
      ? { ...ADMIN_PERMISSIONS, ...(u.permissions || {}), canManageTeam: true }
      : { ...DEFAULT_USER_PERMISSIONS, ...(u.permissions || {}), canManageTeam: false };
  return {
    id: u.id,
    username: u.username,
    displayName: u.displayName || u.username,
    address: u.address || '',
    signatureDataUrl: u.signatureDataUrl || '',
    hasSignature: Boolean(u.signatureDataUrl),
    role,
    active: u.active !== false,
    teamId: u.teamId || '',
    teamRole: u.teamRole === 'lead' || role === 'dev' ? 'lead' : 'member',
    permissions,
    notes: u.notes || '',
    createdAt: u.createdAt || null,
    lastLoginAt: u.lastLoginAt || null,
  };
}

// Lightweight in-memory session token store with 7-day absolute TTL & 2-hour idle timeout
const SESSION_TTL_MS = 7 * 24 * 60 * 60 * 1000;
const IDLE_TIMEOUT_MS = 2 * 60 * 60 * 1000;
const sessions = new Map();

export function createSession(userId, meta = {}) {
  const token = crypto.randomBytes(32).toString('hex');
  const now = Date.now();
  sessions.set(token, {
    userId,
    impersonatedBy: meta.impersonatedBy || null,
    loginPortal: meta.loginPortal || 'user',
    createdAt: now,
    lastSeenAt: now,
    expiresAt: now + SESSION_TTL_MS,
  });
  return token;
}

export function getSession(token) {
  if (!token) return null;
  const entry = sessions.get(token);
  if (!entry) return null;
  const now = Date.now();
  if (now > entry.expiresAt || (entry.lastSeenAt && now - entry.lastSeenAt > IDLE_TIMEOUT_MS)) {
    sessions.delete(token);
    return null;
  }
  entry.lastSeenAt = now;
  return entry;
}

export function revokeSession(token) {
  if (token) sessions.delete(token);
}

export function revokeUserSessions(userId) {
  for (const [token, entry] of sessions.entries()) {
    if (entry.userId === userId) sessions.delete(token);
  }
}

export function countActiveSessions(userId = null) {
  const now = Date.now();
  let count = 0;
  for (const [token, entry] of sessions.entries()) {
    if (now > entry.expiresAt || (entry.lastSeenAt && now - entry.lastSeenAt > IDLE_TIMEOUT_MS)) {
      sessions.delete(token);
      continue;
    }
    if (!userId || entry.userId === userId) count += 1;
  }
  return count;
}

export function extractBearerToken(req) {
  const auth = String(req.headers.authorization || '');
  if (auth.toLowerCase().startsWith('bearer ')) {
    return auth.slice(7).trim();
  }
  if (req.query?.token) return String(req.query.token).trim();
  return '';
}
