# PulseWA — WhatsApp Tuition & Sharing CRM (v1.5.0)

Built for **Tuition Teachers & Coaching Classes** — complete **Node.js + Baileys Web App** and **Native Material Design 3 Android App** with **real PDF receipts, student rosters, Admin role promotion, collaborative Admin Teams, and hardened device & data security**.

## Direct Android APK Download (v1.5.0)
- **[Download PulseWA-CRM-release.apk](https://github.com/chakrabortytarun343-svg/pulsewa-whatsapp-crm/raw/main/downloads/PulseWA-CRM-release.apk)** (Android 7.0+ / target SDK 35, `versionCode 7`, signed release)

## What's New in v1.5.0 (Device Safety & Unauthorized Access Protection)
- **Android Device Safety**:
  - Disabled `adb`/cloud backups & Android 12+ device-to-device data extraction (`allowBackup="false"`, `fullBackupContent="false"`, `data_extraction_rules.xml`).
  - Blocked global cleartext HTTP via `network_security_config.xml` (HTTPS enforced for all remote servers; plaintext HTTP allowed only on `localhost`/`127.0.0.1`/`10.0.2.2`).
  - Encrypted stored session Bearer tokens with hardware-backed **Android Keystore AES-256-GCM** (`SecureCrypto.java`).
  - Applied **`FLAG_SECURE`** on `LoginActivity` & `DevConsoleActivity` to block screenshots, screen recording, and recents-thumbnail leaks.
  - Added **15-minute session inactivity auto-lock** and auth guards across `MainActivity`, `TuitionActivity`, and `ChatActivity`.
  - Disabled HTTP redirects (`setInstanceFollowRedirects(false)`) & capped response reads (`5 MB`) in `ApiClient.java`, sanitized PDF filenames against path traversal, and neutralized CSV formula injection.
- **Web CRM Access Control**:
  - Bound server to **`127.0.0.1` loopback by default** (`HOST=0.0.0.0` opt-in for trusted LAN), restricted Socket.IO CORS to same-origin/loopback, disabled `X-Powered-By`, and added `CSP`, `CORP: same-origin`, and `Permissions-Policy` headers.
  - Locked `data/` directory to `0700` and JSON store files to `0600` (owner-only read/write).
  - Restricted destructive/global endpoints (`PATCH /api/settings`, `POST /api/demo/reset`, `PATCH /api/tuition/institute`, `DELETE /api/tuition/batches|students|exams/:id`) to `ADMIN` / `DEV` only.
  - Added **2-hour idle session timeout**, PDF `Content-Disposition` header-injection sanitization, and CSV formula-injection neutralization.

## Previous Updates (v1.4.1 — Android Dashboard Cleanup)
- Removed duplicate horizontal pill strip, cleaned top bar, moved `Tuition` into the **5-tab bottom navigation bar**, moved `Demo`/`Live` & `Out` into the Account card, fixed emerald active nav pill, rounded avatar/role pills, and `Open Pipeline` text fit.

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
