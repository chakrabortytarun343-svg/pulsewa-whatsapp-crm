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
  const contacts = [
    {
      id: '919820112233@s.whatsapp.net',
      name: 'Priya Nair',
      phone: '+91 98201 12233',
      company: 'Kaveri Studio',
      email: 'priya@kaveristudio.in',
      stage: 'proposal',
      dealValue: 48000,
      owner: 'Aarav',
      tags: ['VIP', 'Hot Lead', 'Quote Sent'],
      starred: true,
      unreadCount: 2,
      msgs: [
        { dir: 'in', d: 6, h: 10, m: 12, text: 'Hi! Saw your festive catalog link on WhatsApp. Could you share pricing for 120 custom gift hampers?' },
        { dir: 'out', d: 6, h: 10, m: 16, text: 'Hi Priya! Thanks for reaching out. For 120 custom hampers our corporate tier is ₹400/unit with logo sleeves. Sharing the lookbook PDF link shortly.' },
        { dir: 'in', d: 4, h: 15, m: 24, text: 'Looks great. Can we swap the dark chocolate box for roasted almonds?' },
        { dir: 'out', d: 4, h: 15, m: 31, text: 'Yes, completely possible at no extra cost above 100 units. Sent the revised quote for ₹48,000.' },
        { dir: 'in', d: 0, h: 9, m: 42, text: 'Finance approved the budget! Can we lock dispatch for Friday?' },
        { dir: 'in', d: 0, h: 9, m: 44, text: 'Also please share the GST invoice link so I can release the advance.' },
      ],
      notes: [
        { id: makeId('note'), text: 'High priority — annual corporate gifting client, potential Q1 reorder.', author: 'Aarav', createdAt: daysAgo(4, 15, 35) },
      ],
    },
    {
      id: '919811223344@s.whatsapp.net',
      name: 'Rohan Mehta',
      phone: '+91 98112 23344',
      company: 'Mehta Retail Hub',
      email: 'rohan@mehtaretail.in',
      stage: 'won',
      dealValue: 125000,
      owner: 'Neha',
      tags: ['Wholesale', 'VIP', 'Repeat'],
      starred: true,
      unreadCount: 0,
      msgs: [
        { dir: 'in', d: 13, h: 11, m: 5, text: 'Hey Neha, stock is running low on the SKU-204 matte bottles. Need 500 pcs.' },
        { dir: 'out', d: 13, h: 11, m: 9, text: 'Morning Rohan! We have 620 pcs ready in the Pune warehouse. Same ₹250 wholesale rate.' },
        { dir: 'in', d: 12, h: 14, m: 18, text: 'Perfect, please book 500 and share transport tracking.' },
        { dir: 'out', d: 12, h: 14, m: 29, text: 'Order confirmed (#WH-8841). Dispatch scheduled tomorrow morning with Delhivery Cargo.' },
        { dir: 'in', d: 8, h: 16, m: 50, text: 'Received in great condition! Will reorder the travel mugs next week.' },
        { dir: 'out', d: 8, h: 16, m: 58, text: 'Awesome to hear, Rohan! I will ping you the updated travel mug catalog before Monday.' },
      ],
      notes: [
        { id: makeId('note'), text: 'Paid via NEFT same day. Ask for referral testimonial.', author: 'Neha', createdAt: daysAgo(8, 17, 10) },
      ],
    },
    {
      id: '919900445566@s.whatsapp.net',
      name: 'Ananya Iyer',
      phone: '+91 99004 45566',
      company: 'Solace Interiors',
      email: 'ananya@solaceinteriors.co',
      stage: 'qualified',
      dealValue: 32000,
      owner: 'Aarav',
      tags: ['Catalog', 'Follow-up'],
      starred: false,
      unreadCount: 1,
      msgs: [
        { dir: 'in', d: 9, h: 12, m: 40, text: 'Hello, do you offer trade discounts for interior designers?' },
        { dir: 'out', d: 9, h: 12, m: 48, text: 'Hi Ananya! Yes, registered studios get 18% off on curated orders. Would you like our trade brochure?' },
        { dir: 'in', d: 7, h: 17, m: 15, text: 'Yes please send it over on WhatsApp.' },
        { dir: 'out', d: 7, h: 17, m: 19, text: 'Here is our 2026 Trade Catalog: https://shop.example/trade-2026 — let me know which finishes catch your eye!' },
        { dir: 'in', d: 1, h: 11, m: 28, text: 'Really like the terracotta & brushed brass set. Do you have samples in Bengaluru?' },
      ],
      notes: [
        { id: makeId('note'), text: 'Offer sample kit pickup from Indiranagar partner store.', author: 'Aarav', createdAt: daysAgo(1, 11, 40) },
      ],
    },
    {
      id: '919765432109@s.whatsapp.net',
      name: 'Vikram Sharma',
      phone: '+91 97654 32109',
      company: 'NorthStar Events',
      email: 'vikram@northstarevents.in',
      stage: 'followup',
      dealValue: 74000,
      owner: 'Kabir',
      tags: ['Quote Sent', 'Hot Lead', 'Follow-up'],
      starred: true,
      unreadCount: 0,
      msgs: [
        { dir: 'in', d: 11, h: 16, m: 8, text: 'Need 250 welcome kits for a summit on 18 Jan. Budget around ₹300 each.' },
        { dir: 'out', d: 11, h: 16, m: 22, text: 'Hi Vikram, we can definitely hit ₹296/unit with notebook, pen, tote, and custom badge. Sharing quote now.' },
        { dir: 'in', d: 5, h: 13, m: 10, text: 'Checking with our sponsor team and will confirm by mid-week.' },
        { dir: 'out', d: 2, h: 10, m: 5, text: 'Quick check-in Vikram — let us know if you need mockup images for the sponsor deck!' },
      ],
      notes: [
        { id: makeId('note'), text: 'Follow up Thursday morning before 11 AM. Sponsor sign-off pending.', author: 'Kabir', createdAt: daysAgo(2, 10, 12) },
      ],
    },
    {
      id: '919845678901@s.whatsapp.net',
      name: 'Sneha Patel',
      phone: '+91 98456 78901',
      company: 'Bloom Wellness',
      email: 'sneha@bloomwellness.in',
      stage: 'won',
      dealValue: 28500,
      owner: 'Neha',
      tags: ['Repeat', 'Catalog'],
      starred: false,
      unreadCount: 0,
      msgs: [
        { dir: 'in', d: 14, h: 9, m: 50, text: 'Hi! Received your WhatsApp broadcast about the aromatherapy diffuser bundle.' },
        { dir: 'out', d: 14, h: 9, m: 54, text: 'Hi Sneha! Glad you saw it. Bundle is ₹28,500 for 30 studio units including refills.' },
        { dir: 'in', d: 10, h: 18, m: 2, text: 'Let us go ahead with 30 units. Same GST details as last month.' },
        { dir: 'out', d: 10, h: 18, m: 11, text: 'Booked! Invoice shared on your email and payment link sent here.' },
        { dir: 'in', d: 9, h: 10, m: 25, text: 'Paid! Thanks for the super fast turnaround.' },
      ],
      notes: [],
    },
    {
      id: '919898123456@s.whatsapp.net',
      name: 'Arjun Kapoor',
      phone: '+91 98981 23456',
      company: 'PeakFit Gyms',
      email: 'arjun@peakfit.in',
      stage: 'new',
      dealValue: 55000,
      owner: 'Kabir',
      tags: ['Hot Lead'],
      starred: false,
      unreadCount: 1,
      msgs: [
        { dir: 'in', d: 0, h: 12, m: 15, text: 'Hey, I got your number from Rohan Mehta. Looking for branded shaker bottles for 4 gym branches.' },
      ],
      notes: [
        { id: makeId('note'), text: 'Inbound referral from Rohan Mehta — prioritize response!', author: 'Kabir', createdAt: daysAgo(0, 12, 18) },
      ],
    },
    {
      id: '919700987654@s.whatsapp.net',
      name: 'Meera Reddy',
      phone: '+91 97009 87654',
      company: 'Deccan Hospitality',
      email: 'meera@deccanhospitality.com',
      stage: 'proposal',
      dealValue: 92000,
      owner: 'Aarav',
      tags: ['Wholesale', 'Quote Sent'],
      starred: false,
      unreadCount: 0,
      msgs: [
        { dir: 'in', d: 5, h: 14, m: 30, text: 'We are renovating 38 boutique rooms and need amenity trays and ceramic dispensers.' },
        { dir: 'out', d: 5, h: 14, m: 42, text: 'Exciting project, Meera! Here is a tailored 38-room package quote totaling ₹92,000.' },
        { dir: 'in', d: 3, h: 11, m: 4, text: 'Can we get 45-day credit terms after a 30% deposit?' },
        { dir: 'out', d: 3, h: 11, m: 38, text: 'We can do 30-day net terms on corporate POs with 40% advance. Let me check if 45 days works with finance.' },
      ],
      notes: [
        { id: makeId('note'), text: 'Awaiting CFO approval for 45-day credit exception.', author: 'Aarav', createdAt: daysAgo(3, 11, 45) },
      ],
    },
    {
      id: '919654321987@s.whatsapp.net',
      name: 'Divya Joshi',
      phone: '+91 96543 21987',
      company: 'Crafted by Divya',
      email: 'divya@craftedbydivya.in',
      stage: 'qualified',
      dealValue: 18000,
      owner: 'Neha',
      tags: ['Support', 'Catalog'],
      starred: false,
      unreadCount: 0,
      msgs: [
        { dir: 'in', d: 7, h: 19, m: 12, text: 'Hi, my courier tracking shows delayed at Jaipur hub. Order #CR-4410.' },
        { dir: 'out', d: 7, h: 19, m: 45, text: 'Hi Divya, sorry for the delay! I raised a priority ticket with the courier and will update you by 10 AM.' },
        { dir: 'out', d: 6, h: 9, m: 35, text: 'Good news — shipment cleared Jaipur hub and is out for delivery today!' },
        { dir: 'in', d: 6, h: 14, m: 22, text: 'Got it just now! Everything looks wonderful, thank you.' },
      ],
      notes: [],
    },
    {
      id: '919822334455@s.whatsapp.net',
      name: 'Karan Malhotra',
      phone: '+91 98223 34455',
      company: 'Apex Tech Solutions',
      email: 'karan@apextech.io',
      stage: 'lost',
      dealValue: 40000,
      owner: 'Kabir',
      tags: ['Follow-up'],
      starred: false,
      unreadCount: 0,
      msgs: [
        { dir: 'in', d: 15, h: 15, m: 10, text: 'Do you do express 48-hour shipping for 200 hoodies?' },
        { dir: 'out', d: 15, h: 15, m: 55, text: 'Unfortunately our custom embroidery takes 4 days minimum, so we cannot hit 48 hours safely.' },
        { dir: 'in', d: 14, h: 11, m: 5, text: 'Understood, we went with a local vendor for this urgent run. Will keep you in mind for Q2!' },
        { dir: 'out', d: 14, h: 11, m: 14, text: 'No worries at all Karan! Reach out anytime ahead of Q2.' },
      ],
      notes: [
        { id: makeId('note'), text: 'Re-engage in March for Q2 employee onboarding batch.', author: 'Kabir', createdAt: daysAgo(14, 11, 20) },
      ],
    },
    {
      id: '919910223344@s.whatsapp.net',
      name: 'Siddharth Rao',
      phone: '+91 99102 23344',
      company: 'Veranda Coffee Co.',
      email: 'sid@verandacoffee.in',
      stage: 'followup',
      dealValue: 36000,
      owner: 'Neha',
      tags: ['Wholesale', 'Follow-up', 'Catalog'],
      starred: false,
      unreadCount: 1,
      msgs: [
        { dir: 'in', d: 4, h: 13, m: 5, text: 'Interested in custom ceramic espresso cups with our café logo.' },
        { dir: 'out', d: 4, h: 13, m: 18, text: 'Lovely! MOQ is 100 cups at ₹360 each. I shared color options via our share link.' },
        { dir: 'in', d: 2, h: 17, m: 42, text: 'We prefer matte olive green. Can you check kiln lead time?' },
      ],
      notes: [],
    },
  ];

  const chats = {};
  for (const c of contacts) {
    const messages = c.msgs.map((msg, idx) => ({
      id: `demo_${c.id.slice(0, 6)}_${idx}`,
      chatId: c.id,
      direction: msg.dir,
      fromMe: msg.dir === 'out',
      text: msg.text,
      timestamp: daysAgo(msg.d, msg.h, msg.m),
      status: msg.dir === 'out' ? (msg.d > 1 ? 'read' : 'delivered') : 'received',
      source: 'demo',
    }));
    const last = messages[messages.length - 1];
    chats[c.id] = {
      id: c.id,
      name: c.name,
      phone: c.phone,
      company: c.company,
      email: c.email,
      stage: c.stage,
      dealValue: c.dealValue,
      owner: c.owner,
      tags: c.tags,
      starred: c.starred,
      unreadCount: c.unreadCount,
      notes: c.notes,
      lastMessageText: last?.text || '',
      lastMessageAt: last?.timestamp || new Date().toISOString(),
      lastMessageFromMe: last?.fromMe || false,
      messages,
      isGroup: false,
    };
  }

  return { chats };
}

function defaultTemplates() {
  return [
    {
      id: 'tpl_welcome',
      name: 'Warm Lead Welcome',
      category: 'Greeting',
      body: 'Hi {{name}}, thanks for connecting with us! Here is our quick catalog & pricing link: {{link}}. Let me know what you are looking for and I will help right away.',
      usageCount: 34,
      updatedAt: daysAgo(2, 11, 0),
    },
    {
      id: 'tpl_quote_followup',
      name: 'Proposal Follow-up',
      category: 'Sales',
      body: 'Hi {{name}}, checking in on the proposal we shared for {{company}}. Happy to hop on a quick call or adjust quantities — just reply here! ({{agent}})',
      usageCount: 22,
      updatedAt: daysAgo(1, 14, 20),
    },
    {
      id: 'tpl_catalog_share',
      name: 'Festive / New Drop Share',
      category: 'Broadcast',
      body: 'Hey {{name}}! Our latest collection is now live with early wholesale rates. Preview the lookbook here: {{link}} — reply "YES" to reserve samples.',
      usageCount: 19,
      updatedAt: daysAgo(4, 16, 45),
    },
    {
      id: 'tpl_invoice',
      name: 'Payment & GST Link',
      category: 'Operations',
      body: 'Hi {{name}}, your order for {{company}} is ready to confirm! Complete payment securely here: {{link}}. Share the reference number once done so we can fast-track dispatch.',
      usageCount: 15,
      updatedAt: daysAgo(3, 12, 10),
    },
  ];
}

function defaultCampaigns() {
  return [
    {
      id: 'cmp_festive_01',
      name: 'Festive Catalog Drop',
      templateId: 'tpl_catalog_share',
      templateName: 'Festive / New Drop Share',
      segment: 'Tag: Catalog',
      mode: 'demo',
      method: 'whatsapp_web',
      totalRecipients: 42,
      sentCount: 40,
      failedCount: 2,
      repliesCount: 17,
      createdAt: daysAgo(11, 11, 30),
    },
    {
      id: 'cmp_quote_nudge',
      name: 'Open Quote Gentle Nudge',
      templateId: 'tpl_quote_followup',
      templateName: 'Proposal Follow-up',
      segment: 'Stage: Proposal Sent',
      mode: 'demo',
      method: 'whatsapp_web',
      totalRecipients: 18,
      sentCount: 18,
      failedCount: 0,
      repliesCount: 9,
      createdAt: daysAgo(5, 10, 15),
    },
    {
      id: 'cmp_vip_early',
      name: 'VIP Wholesale Preview',
      templateId: 'tpl_welcome',
      templateName: 'Warm Lead Welcome',
      segment: 'Tag: VIP',
      mode: 'demo',
      method: 'wa_link',
      totalRecipients: 12,
      sentCount: 12,
      failedCount: 0,
      repliesCount: 8,
      createdAt: daysAgo(2, 15, 5),
    },
  ];
}

function defaultAutoReplies() {
  return [
    {
      id: 'ar_welcome',
      name: 'Greeting Reply',
      matchType: 'contains',
      keyword: 'hi, hello, hey',
      reply: 'Hi {{name}}! Thanks for messaging us. Check our quick catalog here: {{link}} — let us know what you need and our team will reply shortly.',
      enabled: true,
      skipGroups: true,
      cooldownMin: 30,
      hitCount: 12,
      lastTriggeredAt: daysAgo(1, 11, 20),
      updatedAt: daysAgo(1, 11, 20),
    },
    {
      id: 'ar_price',
      name: 'Pricing & Quote',
      matchType: 'contains',
      keyword: 'price, pricing, rate, quote, catalog',
      reply: 'Hi {{name}}! Here is our latest pricing & lookbook: {{link}}. Reply with your quantity and we will send a custom quote!',
      enabled: true,
      skipGroups: true,
      cooldownMin: 15,
      hitCount: 8,
      lastTriggeredAt: daysAgo(0, 14, 10),
      updatedAt: daysAgo(0, 14, 10),
    },
  ];
}

function defaultTeams() {
  const now = new Date().toISOString();
  return [
    {
      id: 'team_main',
      name: 'Main Campus Team',
      branch: 'HQ · BrightMinds',
      description: 'Shared workspace for co-admins and teachers to manage admissions, parent chats, and fee reminders together.',
      leadId: 'usr_dev_01',
      collabMode: true,
      sharedInbox: true,
      sharedStudents: true,
      createdAt: now,
      notes: [
        {
          id: 'tnote_1',
          author: 'Meera (Admin)',
          authorRole: 'admin',
          text: 'Shared fee reminders with Class 10 Maths batch. Please verify UPI screenshots before issuing receipts.',
          pinned: true,
          resolved: false,
          createdAt: daysAgo(0, 9, 15),
        },
        {
          id: 'tnote_2',
          author: 'Developer Admin',
          authorRole: 'dev',
          text: 'Admin Team Collaboration Mode is enabled — all admins in this team can assign parent chats and share internal notes.',
          pinned: false,
          resolved: false,
          createdAt: daysAgo(1, 16, 40),
        },
      ],
    },
  ];
}

function defaultUsers() {
  const now = new Date().toISOString();
  const userCreds = hashPassword('user123');
  const adminCreds = hashPassword('admin123');
  const devCreds = hashPassword('dev123');
  return [
    {
      id: 'usr_dev_01',
      username: 'dev',
      displayName: 'Developer Admin',
      role: 'dev',
      teamId: 'team_main',
      teamRole: 'lead',
      passwordHash: devCreds.hash,
      salt: devCreds.salt,
      active: true,
      permissions: { ...DEV_PERMISSIONS },
      notes: 'Full developer & role management access',
      createdAt: now,
      lastLoginAt: null,
    },
    {
      id: 'usr_admin_01',
      username: 'admin',
      displayName: 'Meera (Admin)',
      role: 'admin',
      teamId: 'team_main',
      teamRole: 'lead',
      passwordHash: adminCreds.hash,
      salt: adminCreds.salt,
      active: true,
      permissions: { ...ADMIN_PERMISSIONS },
      notes: 'Co-admin collaborating in Main Campus Team',
      createdAt: now,
      lastLoginAt: null,
    },
    {
      id: 'usr_agent_01',
      username: 'agent',
      displayName: 'Aarav (Teacher)',
      role: 'user',
      teamId: 'team_main',
      teamRole: 'member',
      passwordHash: userCreds.hash,
      salt: userCreds.salt,
      active: true,
      permissions: { ...DEFAULT_USER_PERMISSIONS },
      notes: 'Standard teacher / agent account',
      createdAt: now,
      lastLoginAt: null,
    },
  ];
}

function createInitialStore() {
  return {
    version: 2,
    mode: 'demo',
    settings: {
      workspaceName: 'PulseWA Tuition CRM',
      defaultAgent: 'Aarav',
      agents: ['Aarav', 'Meera', 'Neha', 'Kabir'],
      defaultShareLink: 'https://shop.example/catalog-2026',
      safeDelayMs: 2500,
      autoReplyEnabled: true,
      autoReplyDelayMs: 1200,
      teamCollabEnabled: true,
    },
    demo: createDemoDataset(),
    live: { chats: {} },
    templates: defaultTemplates(),
    campaigns: defaultCampaigns(),
    autoReplies: defaultAutoReplies(),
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
    // Migrate legacy accounts missing teamId
    const fallbackTeam = state.teams[0]?.id || '';
    for (const u of state.users) {
      if (u.teamId === undefined) u.teamId = fallbackTeam;
      if (!u.teamRole) u.teamRole = u.role === 'dev' || u.role === 'admin' ? 'lead' : 'member';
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

export async function createUserAccount({ username, displayName, password, role = 'user', teamId = '', teamRole = 'member', permissions, notes = '' }) {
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
  const creds = hashPassword(String(password));
  const account = {
    id: makeId('usr'),
    username: cleanUser,
    displayName: String(displayName || cleanUser).trim(),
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


