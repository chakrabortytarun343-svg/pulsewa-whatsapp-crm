# PulseWA CRM — Native Android App

A native Android (Material Design 3, Java) companion & standalone app for **PulseWA — WhatsApp Web Sharing CRM**.

## Features

- **Dashboard**: 7d / 14d / 30d KPIs (Messages, Avg Response, Conversations, Open Pipeline), custom native Canvas **Message Volume** grouped bar chart, **Pipeline Stages** breakdown, **Peak Reply Hours** 7×24 heatmap, and one-tap **Share CSV** Android share sheet export.
- **Inbox & Chat Thread**: Searchable conversation list with `All / Unread / Needs Reply / Starred` filter chips, WhatsApp-style chat thread, quick-reply template insertion, CRM Details sheet (stage, deal value in `₹`, private notes), star toggle, and direct **`wa.me`** WhatsApp launch button.
- **Share & Templates**: Create reusable templates with `{{name}}`, `{{company}}`, `{{agent}}`, and `{{link}}` placeholders, preview live, launch the **Android / WhatsApp Share Sheet**, or tap personalized **`wa.me`** links for each contact.
- **WhatsApp Web QR Bridge (`WA Login`)**: Works immediately offline in **Demo** mode, or enter your running `whatsapp-sharing-crm` server URL (e.g., `http://192.168.1.25:3030`) to generate/scan the live Baileys QR code and sync real chats in **Live WA** mode.

## Build Debug APK

```bash
cd pulsewa-android
gradle assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`
