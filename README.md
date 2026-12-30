# PulseWA — WhatsApp Tuition & Sharing CRM (v1.3.0)

Built for **Tuition Teachers & Coaching Classes** — complete **Node.js + Baileys Web App** and **Native Material Design 3 Android App** with **real PDF receipts, student rosters, Admin role promotion, and collaborative Admin Teams**.

## Direct Android APK Download (v1.3.0)
- **[Download PulseWA-CRM-release.apk](https://github.com/chakrabortytarun343-svg/pulsewa-whatsapp-crm/raw/main/downloads/PulseWA-CRM-release.apk)** (Android 7.0+ / target SDK 35, `versionCode 4`, signed release)

## What's New in v1.3.0
- **Simplified, Premium UI**: Refined warm-alabaster, forest-emerald & slate palette, subtle hairline borders, frosted glass topbar/modals, tabular numerals, calm grouped sidebar navigation (`Workspace` / `Automation` / `Administration`), and **fixed the missing `Tuition Hub` sidebar link** on web.
- **3-Tier Roles & Admin Promotion**: Upgrade accounts between **`USER`** (Teacher / Staff), **`ADMIN`** (Co-Owner / Team Lead), and **`DEV`** (Developer) with one-click **`Make Admin`** / **`Remove Admin`** buttons inside the upgraded **Developer Console** (plus search, role filter chips, and KPI cards).
- **Admins Working in Teams**: New **Team Workspace** (Web & Android) with global **Admin Team Collaboration Mode** toggle, multi-team support, shared inbox/student toggles, member assignment, and **Internal Admin Handoff Notes** (post, pin, resolve, delete) synced in real time.
- **Default Accounts**: Developer `dev` / `dev123`, Admin `admin` / `admin123`, Teacher `agent` / `user123`.

## Previous Fixes (v1.2.0)
- **Security & Auth**: Socket.IO token auth middleware, clean logout state reset, Android Bearer token sync, and UI permission enforcement.
- **Tuition & Alerts Reliability**: Fixed missing-exam alerts returning HTTP `400`, empty batch group link warnings, phone/fee validation, batch deletion student reassignment, and `PATCH` endpoints for students & exams.
- **Android 15 & PDF Polish**: Edge-to-edge inset padding across all 5 activities, deprecation fixes, null guards, right-aligned monetary columns, and multi-page roster headers.

## Tuition Teacher Features
- **New Student Admission** — student & parent details, batch assignment, admission + monthly fee, payment mode, auto roll number & receipt number.
- **Admission & Fee Success Receipt PDFs** — official branded A4 PDF receipts (`pdfkit` on web, native `PdfDocument` on Android) ready to print or share on WhatsApp.
- **Fees Due Tracker & WhatsApp Alerts** — overdue/partial/paid tracking, record payments (auto-generates receipt), add monthly fee cycle, and send one-tap or batch fee reminders.
- **Exam Alerts** — schedule tests with date, time, marks & syllabus, and alert the exact batch on WhatsApp.
- **Existing Students Roster PDF** — filter by batch or all students and export a clean formatted PDF directory.
- **Specific Batch WhatsApp Group Links** — store each class invite link (`https://chat.whatsapp.com/...`) and send the right link on admission or to an entire batch.

## CRM, Automation & Auth Features
- **Account Login & Developer Login Windows** (`agent / user123` and `dev / dev123` — change passwords inside **Dev Console**).
- **Custom Auto-Replies (`+ Add Reply` / `+ Add`)** — automatic keyword responses on incoming WhatsApp Web messages with cooldowns & group skipping.
- **Quick Analytics Dashboard, 3-Pane Inbox, Pipeline Board, Share Templates & Direct WhatsApp Web QR Login**.

## Quick Start (Web Server)
Requires **Node.js 20+**.
```bash
cd whatsapp-sharing-crm
npm install
npm start
```
Open `http://localhost:3030` on your computer.
