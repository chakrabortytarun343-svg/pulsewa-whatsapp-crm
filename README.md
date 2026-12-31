# PulseWA — WhatsApp Tuition & Sharing CRM (v1.4.1)

Built for **Tuition Teachers & Coaching Classes** — complete **Node.js + Baileys Web App** and **Native Material Design 3 Android App** with **real PDF receipts, student rosters, sideways taskbar, Admin role promotion, and collaborative Admin Teams**.

## Direct Android APK Download (v1.4.1)
- **[Download PulseWA-CRM-release.apk](https://github.com/chakrabortytarun343-svg/pulsewa-whatsapp-crm/raw/main/downloads/PulseWA-CRM-release.apk)** (Android 7.0+ / target SDK 35, `versionCode 6`, signed release)

## What's New in v1.4.1 (Android Dashboard Cleanup)
- **Removed duplicate horizontal pill strip** under the Dashboard header.
- **Minimal top bar**: moved `Tuition` into the **5-tab bottom navigation bar** (`Dashboard` | `Inbox` | `Tuition` | `Share` | `WA Login`), and moved `Demo`/`Live` pill & `Out` (Sign Out) into the **Account card**.
- **UI polish**: emerald active bottom-nav pill (replacing default lavender), rounded `12dp` avatar, rounded role badge pill, fixed `Open Pipeline` subtitle overflow, and bottom scroll padding so the `+` FAB never covers the chart.

## What's New in v1.4.0
- **Sideways Dashboard Taskbar**: Converted the web navigation rail into a sleek sticky horizontal top taskbar giving full width to every view, and added a matching horizontal quick-action taskbar inside the Android Dashboard.
- **Account + Developer Console Block**: Dedicated Account area (both in the taskbar and as a card at the top of the Dashboard on Web & Android) with **My Account** (profile/password/sign-out), **Teams** (for Admins & Devs), and **Developer Console** right inside the same area when signed in as a Developer.
- **Clean, Credential-Free Login Window**: Removed all default username/password hints and role-specific placeholders from both Web & Android login screens.
- **Editable Username & Password in Developer Console**: Developers can now change **both username and password** for any account (including their own Developer account) without losing their active session.
- **Security & Weakness Hardening**: Added HTTP security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`), brute-force login throttling (Web HTTP `429` + Android 30s lock after 5 bad attempts), `POST /api/auth/profile` self-service password change, and upgraded Android password hashing to **PBKDF2WithHmacSHA256** (10,000 iterations, backward-compatible with legacy SHA-256).

## Previous Updates (v1.3.0)
- **3-Tier Roles & Admin Promotion**: `USER` (Teacher/Staff), `ADMIN` (Co-Owner/Team Lead), and `DEV` (Developer) with one-click `Make Admin` / `Remove Admin` controls, live search, role filter chips, and audit logging.
- **Admins Working in Teams**: Multi-team Workspace with global/per-team collaboration mode toggles, shared inbox/student flags, member management, and real-time Admin Handoff Notes.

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
