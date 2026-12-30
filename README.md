# PulseWA — WhatsApp Web Sharing CRM

A complete **WhatsApp Web Sharing CRM** with both a **Node.js + Baileys Web App** and a **Native Material Design 3 Android App**.

## Download Android APK
Download the signed release APK directly to your phone:
- **[PulseWA-CRM-release.apk](https://github.com/chakrabortytarun343-svg/pulsewa-whatsapp-crm/raw/main/downloads/PulseWA-CRM-release.apk)** (`4.5 MB`, Android 7.0+ / target SDK 35)

## Features
- **Account Login & Developer Login Windows**: Separate normal user login (`agent` / `user123`) and developer portal (`dev` / `dev123`). Developers can create, edit, reset passwords, suspend/activate, toggle permissions, impersonate, and delete normal accounts.
- **Custom Auto-Replies (`+ Add Reply` / `+ Add`)**: Trigger automatic replies on incoming WhatsApp Web messages (*Exact → Starts with → Contains → Any message*), with comma-separated keywords, cooldowns, group skipping, typing delay, and live testing.
- **Quick Analytics Dashboard**: KPI deltas, daily inbound vs outbound bar chart, 7×24 peak reply-hour heatmap, pipeline breakdown, response speed distribution, and CSV/JSON exports.
- **3-Pane Conversation Inbox**: Filterable chat list, WhatsApp-style thread, template picker, tags, pipeline stage, deal value, internal notes, and direct `wa.me` links.
- **Share & Templates Hub**: Personalized `{{name}}`, `{{company}}`, `{{agent}}`, `{{link}}` merge tags with safe `wa.me` click-to-chat links or throttled WhatsApp Web sends.
- **Direct WhatsApp Web QR Login**: Built on `@whiskeysockets/baileys` multi-device protocol (no headless Chromium required).

## Quick Start (Web CRM Server)
Requires **Node.js 20+**.
```bash
cd whatsapp-sharing-crm
npm install
npm start
```
Open `http://localhost:3030` on your computer.
*(Change default login passwords inside **Dev Console** before exposing on any shared network.)*

## Build Android APK
Open `pulsewa-android/` in Android Studio or run:
```bash
cd pulsewa-android
gradle assembleDebug
```
For signed release builds, pass `PULSEWA_KEYSTORE`, `PULSEWA_STORE_PASS`, `PULSEWA_KEY_ALIAS`, and `PULSEWA_KEY_PASS` via Gradle properties or environment variables.

## Notes
- `@whiskeysockets/baileys` uses the unofficial WhatsApp Web multi-device protocol. Keep sends throttled or prefer `wa.me` share links to avoid account limits. Never commit or share `data/auth/` or your signing keystore.
