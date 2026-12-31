# PulseWA — WhatsApp Tuition & Sharing CRM (v1.6.0)

Built for **Tuition Teachers & Coaching Classes** — complete **Node.js + Baileys Web App** and **Native Material Design 3 Android App** with **real PDF receipts featuring account name, address & uploaded signature, class-wise fee & subject plans, clean empty start, bigger non-clipping UI & rounded pop-ups, and hardened device & data security**.

## Direct Android APK Download (v1.6.0)
- **[Download PulseWA-CRM-release.apk](https://github.com/chakrabortytarun343-svg/pulsewa-whatsapp-crm/raw/main/downloads/PulseWA-CRM-release.apk)** (Android 7.0+ / target SDK 35, `versionCode 8`, signed release)

## What's New in v1.6.0
- **Account Name & Address on Receipts**:
  - Dev Console Add/Edit Account now includes an **Address** field on both Web & Android.
  - Admission and fee payment receipts automatically store and print the issuing account's **display name** and **address** (falling back to optional Institute header info only if blank).
- **Signature Upload in My Account**:
  - Upload a signature image (PNG/JPG/WebP, max 500 KB), preview it live, or remove it right inside **My Account** on both Web (with canvas PNG normalization) and Android (with image picker & bitmap scaling).
  - Uploaded signatures render above the **Authorized Signature** line on generated PDF receipts (`pdfkit` on Web and `PdfDocument` on Android).
- **Bigger UI, Zero Cut-Off Letters & Polished Action Pop-Ups**:
  - Enlarged typography, button heights, input heights, padding, and table/card spacing on both Web and Android, replacing tight fixed Android heights (`32dp`–`42dp`) with `wrap_content` + `minHeight` so letters and descenders never clip.
  - Upgraded modals/dialogs on Web (rounded `20px`, generous padding, smooth entrance animation, backdrop dismiss, crisp action footers) and Android (`Theme.PulseWA.Dialog` with `22dp` rounded corners, elevated typography, emerald primary buttons, and padded inputs via `DialogUi`).
- **Clean Fresh Start (No Pre-Added Sample Data)**:
  - Removed all pre-added demo names, tuition batches/groups, exams, sample receipts, chats, templates, auto-replies, and team handoff notes, with targeted v2 upgrade migration stripping known legacy sample IDs while keeping real user-created records intact.
  - Fresh installs start with only the default Developer account and a single empty `"Main Team"`.
- **Class-Wise Tuition Fee & Subject Manager**:
  - Added full **Class Fees** CRUD (`Class Name`, `Subject`, `Monthly Fee`, `Admission Fee`, `Notes`) on both Web and Android.
  - Student admission now works even before creating any batch, with a **Class Fee & Subject** picker that auto-fills class name, subject, admission fee, monthly fee, and amount paid.

## Previous Highlights
- **v1.5.0 (Device Safety & Access Control)**: Android Keystore AES-256-GCM token encryption, `allowBackup="false"`, `network_security_config.xml`, `FLAG_SECURE` on sensitive screens, 15-min idle auto-lock, `127.0.0.1` default Web bind, strict Socket.IO CORS, CSP/CORP/Permissions-Policy, `0700`/`0600` store permissions, RBAC on destructive routes, PDF path sanitization, CSV formula neutralization.
- **v1.4.1 / v1.4.0**: Sideways Web top taskbar, Account + Dev Console block, 5-tab Android bottom navigation, credential-free login screens, editable username & password in Dev Console, brute-force login throttle, PBKDF2 password hashing on Android.
- **v1.3.0**: 3-tier roles (`USER` / `ADMIN` / `DEV`), one-click `Make Admin` / `Remove Admin`, collaborative Admin Teams with handoff notes.

## Tuition Teacher Features
- **Class-Wise Fee & Subject Plans** — add, edit, and delete fees per class and subject.
- **New Student Admission** — optional batch assignment, auto roll/receipt number, and instant receipt PDF with issuer name, address & signature.
- **Fees Due Tracker & WhatsApp Alerts** — overdue/partial/paid tracking, record payments, monthly fee cycle, and one-tap/batch fee reminders.
- **Exam Alerts, Roster PDF & Specific Batch Group Links**.

## CRM, Automation & Auth Features
- **Account Login & Developer Login Windows** (no hardcoded credential hints on login screens — update credentials anytime inside **Developer Console**).
- **Custom Auto-Replies**, **Quick Analytics Dashboard**, **3-Pane Inbox**, **Pipeline Board**, **Share Templates**, and **Direct WhatsApp Web QR Login**.

## Quick Start (Web Server)
Requires **Node.js 20+**.
```bash
cd whatsapp-sharing-crm
npm install
npm start
```
Open `http://localhost:3030` on your computer.
