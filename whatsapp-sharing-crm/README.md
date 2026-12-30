# PulseWA — WhatsApp Web Sharing CRM

A lightweight, self-hosted **WhatsApp Web Sharing CRM** with direct multi-device QR login (`@whiskeysockets/baileys`), real-time conversation management, reusable share templates, `wa.me` click-to-chat campaign links, and an instant analytics dashboard.

## Features

- **Direct WhatsApp Web QR Login** (`WhatsApp Login` tab): Scan once with *WhatsApp → Linked Devices → Link a Device*. Credentials persist locally in `data/auth/` (no headless Chromium required).
- **Demo & Live Modes**: Starts immediately in **Demo Workspace** with realistic conversations, pipeline deals, and metrics so you can explore everything right away, then flip to **Live WA** once connected.
- **Quick Analytics Dashboard**: KPI strip (messages, avg first response time, reply rate, unread/needs reply, open pipeline & won value), daily inbound vs outbound chart, 7×24 peak-hours heatmap, response-speed distribution, pipeline stage breakdown, tag stats, team workload, and one-click CSV/JSON export.
- **3-Pane Conversation Inbox**: Filter by unread / needs reply / starred / stage / tag, live search across messages, WhatsApp-style thread with quick-reply templates, pipeline & tag editor, internal CRM notes, and direct `wa.me` links.
- **Pipeline Board & Table**: Track leads from *New Lead → Qualified → Proposal Sent → Follow-up → Won / Lost*.
- **Share & Templates Hub**: Build personalized templates (`{{name}}`, `{{company}}`, `{{agent}}`, `{{link}}`) and either generate safe **`wa.me` click-to-chat links** or send through your connected WhatsApp Web session with configurable delay throttling.

## Quick Start

```bash
cd whatsapp-sharing-crm
npm install
npm start
```

Open `http://localhost:3030` in your browser.

## Notes on WhatsApp Web Usage

- This app uses the unofficial multi-device WhatsApp Web protocol via `@whiskeysockets/baileys`. It works best for small teams/personal CRM workflows on your own machine or stateful server.
- To avoid account restrictions, keep automated sends conservative (use personalized delays or the built-in `wa.me` click-to-chat share mode). For large-scale commercial broadcasts, switch to the official **WhatsApp Business Cloud API**.
- Keep `data/auth/` private — it stores your linked WhatsApp session keys.
