import fs from 'node:fs/promises';
import path from 'node:path';
import pino from 'pino';
import QRCode from 'qrcode';
import {
  makeWASocket,
  useMultiFileAuthState,
  DisconnectReason,
  fetchLatestBaileysVersion,
  Browsers,
} from '@whiskeysockets/baileys';
import {
  appendMessage,
  formatPhoneFromJid,
  getConversation,
  getSettings,
  matchAutoReply,
  recordAutoReplyHit,
  upsertConversation,
} from './store.js';

const AUTH_DIR = path.resolve(process.cwd(), 'data', 'auth');

function extractMessageText(msg) {
  const m = msg?.message;
  if (!m) return '';
  if (m.conversation) return m.conversation;
  if (m.extendedTextMessage?.text) return m.extendedTextMessage.text;
  if (m.imageMessage) return m.imageMessage.caption || '[Image]';
  if (m.videoMessage) return m.videoMessage.caption || '[Video]';
  if (m.documentMessage) return m.documentMessage.caption || `[Document: ${m.documentMessage.fileName || 'file'}]`;
  if (m.audioMessage) return '[Voice note / Audio]';
  if (m.stickerMessage) return '[Sticker]';
  if (m.locationMessage) return `[Location: ${m.locationMessage.name || 'shared pin'}]`;
  if (m.contactMessage) return `[Contact: ${m.contactMessage.displayName || 'vCard'}]`;
  if (m.buttonsResponseMessage?.selectedDisplayText) return m.buttonsResponseMessage.selectedDisplayText;
  if (m.listResponseMessage?.title) return m.listResponseMessage.title;
  if (m.templateButtonReplyMessage?.selectedDisplayText) return m.templateButtonReplyMessage.selectedDisplayText;
  return '';
}

function toIsoTimestamp(rawTs) {
  if (!rawTs) return new Date().toISOString();
  const num = typeof rawTs === 'object' && typeof rawTs.toNumber === 'function'
    ? rawTs.toNumber()
    : Number(rawTs);
  if (!Number.isFinite(num) || num <= 0) return new Date().toISOString();
  const ms = num > 1e12 ? num : num * 1000;
  return new Date(ms).toISOString();
}

export function normalizeJid(input = '') {
  const trimmed = String(input).trim();
  if (!trimmed) return '';
  if (trimmed.includes('@')) return trimmed;
  let digits = trimmed.replace(/\D/g, '');
  if (digits.length === 10) digits = `91${digits}`;
  return digits ? `${digits}@s.whatsapp.net` : '';
}

export class WhatsAppManager {
  constructor(onEvent = () => {}) {
    this.onEvent = onEvent;
    this.sock = null;
    this.reconnectTimer = null;
    this.manualDisconnect = false;
    this.status = {
      state: 'idle', // idle | connecting | qr_ready | connected | reconnecting | logged_out | error
      qrDataUrl: null,
      user: null,
      lastError: null,
      connectedAt: null,
      syncedChats: 0,
      syncedMessages: 0,
      hasSavedSession: false,
    };
  }

  async initCheck() {
    try {
      const files = await fs.readdir(AUTH_DIR);
      this.status.hasSavedSession = files.includes('creds.json');
    } catch {
      this.status.hasSavedSession = false;
    }
    return this.getStatus();
  }

  getStatus() {
    return { ...this.status };
  }

  emitStatus(patch = {}) {
    this.status = { ...this.status, ...patch };
    this.onEvent('wa:status', this.getStatus());
  }

  async connect() {
    if (this.sock && (this.status.state === 'connected' || this.status.state === 'connecting' || this.status.state === 'qr_ready')) {
      return this.getStatus();
    }

    this.manualDisconnect = false;
    clearTimeout(this.reconnectTimer);
    this.emitStatus({ state: 'connecting', lastError: null, qrDataUrl: null });

    try {
      await fs.mkdir(AUTH_DIR, { recursive: true });
      const { state, saveCreds } = await useMultiFileAuthState(AUTH_DIR);

      let version;
      try {
        const latest = await fetchLatestBaileysVersion();
        version = latest.version;
      } catch {
        version = undefined;
      }

      const logger = pino({ level: 'silent' });
      const sock = makeWASocket({
        ...(version ? { version } : {}),
        auth: state,
        logger,
        browser: Browsers.ubuntu('PulseWA CRM'),
        printQRInTerminal: false,
        syncFullHistory: false,
        markOnlineOnConnect: false,
        generateHighQualityLinkPreview: false,
      });

      this.sock = sock;
      sock.ev.on('creds.update', saveCreds);

      sock.ev.on('connection.update', async (update) => {
        const { connection, lastDisconnect, qr } = update;

        if (qr) {
          try {
            const qrDataUrl = await QRCode.toDataURL(qr, {
              width: 320,
              margin: 2,
              color: { dark: '#0f172a', light: '#ffffff' },
            });
            this.emitStatus({ state: 'qr_ready', qrDataUrl, lastError: null });
          } catch (err) {
            this.emitStatus({ state: 'error', lastError: `QR render failed: ${err.message}` });
          }
        }

        if (connection === 'open') {
          const id = sock.user?.id || '';
          const phone = formatPhoneFromJid(id);
          this.emitStatus({
            state: 'connected',
            qrDataUrl: null,
            hasSavedSession: true,
            connectedAt: new Date().toISOString(),
            lastError: null,
            user: {
              id,
              phone,
              name: sock.user?.name || phone,
            },
          });
        }

        if (connection === 'close') {
          const code = lastDisconnect?.error?.output?.statusCode;
          const loggedOut = code === DisconnectReason.loggedOut;
          this.sock = null;

          if (loggedOut) {
            await this.clearAuthDir();
            this.emitStatus({
              state: 'logged_out',
              qrDataUrl: null,
              user: null,
              hasSavedSession: false,
              lastError: 'WhatsApp Web session was logged out from your phone. Scan a new QR code to reconnect.',
            });
          } else if (this.manualDisconnect) {
            this.emitStatus({
              state: 'idle',
              qrDataUrl: null,
              user: null,
              lastError: null,
            });
          } else {
            this.emitStatus({
              state: 'reconnecting',
              lastError: lastDisconnect?.error?.message || 'Connection dropped — retrying…',
            });
            this.reconnectTimer = setTimeout(() => {
              this.connect().catch(() => {});
            }, 4000);
          }
        }
      });

      sock.ev.on('messaging-history.set', async ({ chats = [], contacts = [], messages = [] }) => {
        const contactNames = new Map();
        for (const c of contacts) {
          if (c.id && (c.name || c.notify)) contactNames.set(c.id, c.name || c.notify);
        }

        let chatCount = 0;
        for (const ch of chats) {
          if (!ch.id || ch.id === 'status@broadcast') continue;
          await upsertConversation(
            {
              id: ch.id,
              name: ch.name || contactNames.get(ch.id) || formatPhoneFromJid(ch.id),
              unreadCount: Number(ch.unreadCount || 0),
              isGroup: ch.id.endsWith('@g.us'),
            },
            'live'
          );
          chatCount += 1;
        }

        let msgCount = 0;
        for (const msg of messages) {
          const jid = msg?.key?.remoteJid;
          if (!jid || jid === 'status@broadcast') continue;
          const text = extractMessageText(msg);
          if (!text) continue;
          await appendMessage(
            jid,
            {
              id: msg.key.id || `wa_${Date.now()}_${msgCount}`,
              chatId: jid,
              direction: msg.key.fromMe ? 'out' : 'in',
              fromMe: Boolean(msg.key.fromMe),
              text,
              timestamp: toIsoTimestamp(msg.messageTimestamp),
              status: msg.key.fromMe ? 'delivered' : 'received',
              source: 'whatsapp_web',
            },
            'live',
            { name: contactNames.get(jid) || msg.pushName }
          );
          msgCount += 1;
        }

        this.emitStatus({
          syncedChats: this.status.syncedChats + chatCount,
          syncedMessages: this.status.syncedMessages + msgCount,
        });
        this.onEvent('crm:refresh', { mode: 'live', source: 'history' });
      });

      sock.ev.on('contacts.upsert', async (contacts = []) => {
        for (const c of contacts) {
          if (!c.id || c.id === 'status@broadcast') continue;
          const displayName = c.name || c.notify || '';
          if (displayName) {
            await upsertConversation({ id: c.id, name: displayName }, 'live');
          }
        }
        this.onEvent('crm:refresh', { mode: 'live', source: 'contacts' });
      });

      sock.ev.on('messages.upsert', async ({ messages = [], type }) => {
        for (const msg of messages) {
          const jid = msg?.key?.remoteJid;
          if (!jid || jid === 'status@broadcast') continue;
          const text = extractMessageText(msg);
          if (!text) continue;

          const entry = {
            id: msg.key.id || `wa_${Date.now()}`,
            chatId: jid,
            direction: msg.key.fromMe ? 'out' : 'in',
            fromMe: Boolean(msg.key.fromMe),
            text,
            timestamp: toIsoTimestamp(msg.messageTimestamp),
            status: msg.key.fromMe ? 'sent' : 'received',
            source: 'whatsapp_web',
          };

          const result = await appendMessage(jid, entry, 'live', {
            name: !msg.key.fromMe ? msg.pushName : undefined,
            incrementUnread: type === 'notify' && !msg.key.fromMe,
          });

          this.status.syncedMessages += 1;
          this.onEvent('wa:message', { mode: 'live', ...result });

          // Trigger custom auto-reply for fresh incoming messages
          if (type === 'notify' && !msg.key.fromMe) {
            const msgAgeMs = Date.now() - new Date(entry.timestamp).getTime();
            const isFresh = Number.isFinite(msgAgeMs) ? msgAgeMs < 120_000 : true;
            if (isFresh) {
              const rule = matchAutoReply(text, jid.endsWith('@g.us'));
              if (rule) {
                const cdKey = `${jid}::${rule.id}`;
                const lastSent = this.autoReplyCooldowns.get(cdKey) || 0;
                const cooldownMs = Number(rule.cooldownMin || 0) * 60_000;
                if (Date.now() - lastSent >= cooldownMs) {
                  this.autoReplyCooldowns.set(cdKey, Date.now());
                  const settings = getSettings();
                  const contact = getConversation(jid, 'live') || { name: msg.pushName || formatPhoneFromJid(jid) };
                  const replyText = this.renderAutoReply(rule.reply, contact, settings);
                  const delayMs = Math.max(0, Math.min(8000, Number(settings.autoReplyDelayMs ?? 1200)));

                  setTimeout(async () => {
                    try {
                      if (!this.sock || this.status.state !== 'connected') return;
                      const sent = await this.sendText(jid, replyText);
                      const autoResult = await appendMessage(
                        jid,
                        {
                          id: sent.id,
                          chatId: jid,
                          direction: 'out',
                          fromMe: true,
                          text: replyText,
                          timestamp: sent.timestamp,
                          status: 'sent',
                          source: 'auto_reply',
                        },
                        'live'
                      );
                      const updatedRule = await recordAutoReplyHit(rule.id);
                      this.onEvent('wa:message', { mode: 'live', ...autoResult });
                      this.onEvent('crm:auto_reply', { mode: 'live', rule: updatedRule, chatId: jid, replyText });
                    } catch {
                      // Allow retry later if send failed
                      this.autoReplyCooldowns.delete(cdKey);
                    }
                  }, delayMs);
                }
              }
            }
          }
        }
      });

      return this.getStatus();
    } catch (err) {
      this.emitStatus({
        state: 'error',
        lastError: err?.message || 'Unable to start WhatsApp Web socket.',
      });
      return this.getStatus();
    }
  }

  async sendText(targetJidOrPhone, text) {
    if (!this.sock || this.status.state !== 'connected') {
      throw new Error('WhatsApp Web is not connected. Scan the QR code first.');
    }
    const jid = normalizeJid(targetJidOrPhone);
    if (!jid) throw new Error('Invalid recipient phone number or JID.');
    const sent = await this.sock.sendMessage(jid, { text: String(text) });
    return {
      id: sent?.key?.id || `wa_out_${Date.now()}`,
      jid,
      timestamp: toIsoTimestamp(sent?.messageTimestamp),
    };
  }

  async disconnect() {
    this.manualDisconnect = true;
    clearTimeout(this.reconnectTimer);
    if (this.sock) {
      try {
        this.sock.end(undefined);
      } catch {
        // ignore close error
      }
      this.sock = null;
    }
    this.emitStatus({ state: 'idle', qrDataUrl: null, user: null, lastError: null });
    return this.getStatus();
  }

  async clearAuthDir() {
    try {
      await fs.rm(AUTH_DIR, { recursive: true, force: true });
    } catch {
      // ignore missing dir
    }
  }

  async logout() {
    this.manualDisconnect = true;
    clearTimeout(this.reconnectTimer);
    if (this.sock) {
      try {
        await this.sock.logout();
      } catch {
        try {
          this.sock.end(undefined);
        } catch {
          // ignore
        }
      }
      this.sock = null;
    }
    await this.clearAuthDir();
    this.emitStatus({
      state: 'idle',
      qrDataUrl: null,
      user: null,
      hasSavedSession: false,
      syncedChats: 0,
      syncedMessages: 0,
      lastError: null,
    });
    return this.getStatus();
  }
}
