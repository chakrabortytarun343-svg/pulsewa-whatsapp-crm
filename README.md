# PulseWA — WhatsApp Tuition & Sharing CRM (v1.1.0)

Built for **Tuition Teachers & Coaching Classes** — complete **Node.js + Baileys Web App** and **Native Material Design 3 Android App** with **real PDF receipts & student rosters**.

## Direct Android APK Download (v1.1.0)
- **[Download PulseWA-CRM-release.apk](https://github.com/chakrabortytarun343-svg/pulsewa-whatsapp-crm/raw/main/downloads/PulseWA-CRM-release.apk)** (Android 7.0+ / target SDK 35, signed release)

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
