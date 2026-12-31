package com.pulsewa.crm.data;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

public class PdfGenerator {
    private static final int PAGE_W = 595; // A4 @ 72dpi
    private static final int PAGE_H = 842;

    private static String safe(String s, String fallback) {
        return (s == null || s.trim().isEmpty()) ? fallback : s.trim();
    }

    private static String clip(String s, int maxLen) {
        String v = safe(s, "-");
        return v.length() <= maxLen ? v : v.substring(0, maxLen - 1) + "…";
    }

    private static File outputFile(Context ctx, String name) {
        File dir = new File(ctx.getCacheDir(), "pdfs");
        if (!dir.exists()) dir.mkdirs();
        String safeName = (name == null ? "document.pdf" : name).replaceAll("[^a-zA-Z0-9._-]", "_");
        if (safeName.isEmpty() || safeName.startsWith(".")) safeName = "document.pdf";
        if (!safeName.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) safeName += ".pdf";
        return new File(dir, safeName);
    }

    public static File generateReceiptPdf(Context ctx, TuitionRepository.Institute inst, TuitionRepository.Receipt r) throws Exception {
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create());
        Canvas c = page.getCanvas();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        String issuerName = safe(r.issuedByName, safe(inst.teacherName, ""));
        String issuerAddr = safe(r.issuedByAddress, safe(inst.address, ""));
        String headerTitle = !safe(inst.name, "").isEmpty()
                ? inst.name.trim()
                : (!issuerName.isEmpty() ? issuerName : "Tuition Classes");
        String sub1 = !safe(inst.name, "").isEmpty() ? issuerName : "";
        String sub2 = safe(inst.phone, "");
        if (!sub2.isEmpty() && !issuerAddr.isEmpty()) sub2 = sub2 + "  |  " + issuerAddr;
        else if (sub2.isEmpty()) sub2 = issuerAddr;

        // Header
        p.setColor(0xFF0B6E5B);
        c.drawRect(36, 36, PAGE_W - 36, 124, p);
        p.setColor(Color.WHITE);
        p.setTextSize(19f);
        p.setFakeBoldText(true);
        c.drawText(clip(headerTitle, 32), 52, 70, p);
        p.setTextSize(10.5f);
        p.setFakeBoldText(false);
        if (!sub1.isEmpty()) {
            c.drawText(clip(sub1, 52), 52, 91, p);
            if (!sub2.isEmpty()) c.drawText(clip(sub2, 54), 52, 108, p);
        } else if (!sub2.isEmpty()) {
            c.drawText(clip(sub2, 54), 52, 94, p);
        }

        // Receipt badge
        p.setColor(0xFF084F41);
        c.drawRoundRect(PAGE_W - 182, 52, PAGE_W - 50, 106, 8, 8, p);
        p.setColor(0xFFE6F4F0);
        p.setTextSize(9f);
        p.setFakeBoldText(true);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("admission".equals(r.type) ? "ADMISSION RECEIPT" : "FEE RECEIPT", PAGE_W - 116, 71, p);
        p.setColor(Color.WHITE);
        p.setTextSize(11f);
        c.drawText(safe(r.receiptNo, "RCP"), PAGE_W - 116, 91, p);
        p.setTextAlign(Paint.Align.LEFT);

        // Student Info Box
        int y = 152;
        p.setColor(0xFF0F172A);
        p.setTextSize(14f);
        p.setFakeBoldText(true);
        c.drawText("admission".equals(r.type) ? "Admission Confirmed - Official Receipt" : "Tuition Fee Payment Receipt", 36, y, p);
        p.setColor(0xFF64748B);
        p.setTextSize(10f);
        p.setFakeBoldText(false);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("Date: " + safe(r.dateStr, "-"), PAGE_W - 36, y, p);
        p.setTextAlign(Paint.Align.LEFT);

        y += 18;
        p.setColor(0xFFF4F6F4);
        c.drawRoundRect(36, y, PAGE_W - 36, y + 84, 8, 8, p);
        p.setColor(0xFF64748B); p.setTextSize(9f); p.setFakeBoldText(true);
        c.drawText("STUDENT", 52, y + 20, p);
        c.drawText("ROLL NO.", 255, y + 20, p);
        c.drawText("CLASS / BATCH", 375, y + 20, p);
        c.drawText("PARENT", 52, y + 54, p);
        c.drawText("WHATSAPP", 255, y + 54, p);
        c.drawText("MODE", 375, y + 54, p);

        p.setColor(0xFF0F172A); p.setTextSize(11f);
        c.drawText(clip(r.studentName, 26), 52, y + 36, p);
        c.drawText(safe(r.rollNo, "-"), 255, y + 36, p);
        c.drawText(clip(r.batchName, 22), 375, y + 36, p);
        p.setFakeBoldText(false);
        c.drawText(clip(r.parentName, 26), 52, y + 70, p);
        c.drawText(safe(r.parentPhone, "-"), 255, y + 70, p);
        c.drawText(safe(r.paymentMode, "UPI"), 375, y + 70, p);

        // Breakdown table
        y += 110;
        p.setColor(0xFF0F172A);
        c.drawRect(36, y, PAGE_W - 36, y + 28, p);
        p.setColor(Color.WHITE); p.setTextSize(10f); p.setFakeBoldText(true);
        c.drawText("DESCRIPTION", 52, y + 18, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("AMOUNT", PAGE_W - 52, y + 18, p);
        p.setTextAlign(Paint.Align.LEFT);
        y += 28;

        String subjSuffix = (r.subject != null && !r.subject.trim().isEmpty()) ? (" - " + r.subject.trim()) : "";
        if (r.admissionFee > 0) {
            y = drawLineItem(c, p, y, "Admission & Registration Fee", "Rs. " + r.admissionFee);
        }
        if (r.tuitionFee > 0) {
            y = drawLineItem(c, p, y, "Tuition Fee (" + safe(r.batchName, "Class") + subjSuffix + ")", "Rs. " + r.tuitionFee);
        }
        if (r.admissionFee == 0 && r.tuitionFee == 0) {
            y = drawLineItem(c, p, y, "Tuition Fee", "Rs. " + r.totalFee);
        }

        // Summary box
        y += 20;
        p.setColor(0xFFF4F6F4);
        c.drawRoundRect(PAGE_W - 256, y, PAGE_W - 36, y + 88, 8, 8, p);
        p.setColor(0xFF334155); p.setTextSize(10.5f); p.setFakeBoldText(false);
        c.drawText("Total Fee:", PAGE_W - 240, y + 24, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("Rs. " + r.totalFee, PAGE_W - 52, y + 24, p);

        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(0xFF0B6E5B); p.setFakeBoldText(true);
        c.drawText("Amount Paid:", PAGE_W - 240, y + 48, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("Rs. " + r.amountPaid, PAGE_W - 52, y + 48, p);

        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(r.balanceDue > 0 ? 0xFFC62828 : 0xFF15803D);
        c.drawText("Balance Due:", PAGE_W - 240, y + 72, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("Rs. " + r.balanceDue, PAGE_W - 52, y + 72, p);
        p.setTextAlign(Paint.Align.LEFT);

        // Status stamp
        p.setColor(r.balanceDue == 0 ? 0xFFE6F4F0 : 0xFFFEF3C7);
        c.drawRoundRect(36, y + 14, 200, y + 66, 8, 8, p);
        p.setColor(r.balanceDue == 0 ? 0xFF0B6E5B : 0xFFB45309);
        p.setTextSize(13f); p.setFakeBoldText(true);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(r.balanceDue == 0 ? "PAID IN FULL" : "PARTIAL PAID", 118, y + 40, p);
        p.setTextSize(9f); p.setFakeBoldText(false);
        c.drawText(!safe(inst.upiId, "").isEmpty() ? ("UPI: " + inst.upiId.trim()) : "Thank you!", 118, y + 56, p);
        p.setTextAlign(Paint.Align.LEFT);

        // Notes
        if (r.notes != null && !r.notes.trim().isEmpty()) {
            p.setColor(0xFF64748B); p.setTextSize(9.5f);
            c.drawText("Note: " + clip(r.notes, 75), 36, y + 114, p);
        }

        // Signature with uploaded image + account name + address
        y += 192;
        if (r.issuedBySignature != null && !r.issuedBySignature.trim().isEmpty()) {
            try {
                String b64 = r.issuedBySignature.trim();
                if (b64.contains(",")) b64 = b64.substring(b64.indexOf(',') + 1);
                byte[] bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bmp != null) {
                    float maxW = 156f, maxH = 52f;
                    float scale = Math.min(maxW / bmp.getWidth(), maxH / bmp.getHeight());
                    float dw = bmp.getWidth() * scale;
                    float dh = bmp.getHeight() * scale;
                    float left = (PAGE_W - 121f) - (dw / 2f);
                    float top = y - 6f - dh;
                    android.graphics.RectF dst = new android.graphics.RectF(left, top, left + dw, top + dh);
                    c.drawBitmap(bmp, null, dst, p);
                    bmp.recycle();
                }
            } catch (Exception ignored) {
                // Gracefully skip corrupt signature image
            }
        }
        p.setColor(0xFF94A3B8);
        c.drawLine(PAGE_W - 206, y, PAGE_W - 36, y, p);
        p.setColor(0xFF334155); p.setTextSize(9.5f); p.setFakeBoldText(true);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("Authorized Signature", PAGE_W - 121, y + 15, p);
        p.setColor(0xFF0F172A); p.setTextSize(9.5f);
        if (!issuerName.isEmpty()) {
            c.drawText(clip(issuerName, 30), PAGE_W - 121, y + 29, p);
        } else if (!safe(inst.name, "").isEmpty()) {
            c.drawText(clip(inst.name, 30), PAGE_W - 121, y + 29, p);
        }
        if (!issuerAddr.isEmpty()) {
            p.setColor(0xFF64748B); p.setTextSize(8f); p.setFakeBoldText(false);
            c.drawText(clip(issuerAddr, 40), PAGE_W - 121, y + 41, p);
        }

        p.setColor(0xFF94A3B8); p.setTextSize(8f); p.setFakeBoldText(false);
        c.drawText("Generated by PulseWA Tuition CRM", PAGE_W / 2f, PAGE_H - 34, p);
        p.setTextAlign(Paint.Align.LEFT);

        doc.finishPage(page);
        File file = outputFile(ctx, safe(r.receiptNo, "receipt") + ".pdf");
        try (FileOutputStream out = new FileOutputStream(file)) {
            doc.writeTo(out);
        }
        doc.close();
        return file;
    }

    private static int drawLineItem(Canvas c, Paint p, int y, String label, String amt) {
        p.setColor(Color.WHITE);
        c.drawRect(36, y, PAGE_W - 36, y + 32, p);
        p.setColor(0xFFE3E7E3);
        c.drawLine(36, y + 32, PAGE_W - 36, y + 32, p);
        p.setColor(0xFF111B21); p.setTextSize(10.5f); p.setFakeBoldText(false);
        c.drawText(clip(label, 52), 52, y + 20, p);
        p.setFakeBoldText(true);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(amt, PAGE_W - 52, y + 20, p);
        p.setTextAlign(Paint.Align.LEFT);
        return y + 32;
    }

    private static int drawRosterHeader(Canvas c, Paint p, int y) {
        p.setColor(0xFF111B21);
        c.drawRect(32, y, PAGE_W - 32, y + 24, p);
        p.setColor(Color.WHITE); p.setTextSize(8.5f); p.setFakeBoldText(true);
        c.drawText("ROLL", 40, y + 15, p);
        c.drawText("STUDENT", 95, y + 15, p);
        c.drawText("PARENT PHONE", 215, y + 15, p);
        c.drawText("BATCH", 332, y + 15, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("FEE/MO", 488, y + 15, p);
        c.drawText("DUE", PAGE_W - 40, y + 15, p);
        p.setTextAlign(Paint.Align.LEFT);
        return y + 24;
    }

    public static File generateRosterPdf(Context ctx, TuitionRepository repo, String batchId) throws Exception {
        List<TuitionRepository.Student> list = repo.filterStudents(batchId);
        String label = repo.batchName(batchId);
        long totalDue = 0;
        for (TuitionRepository.Student s : list) totalDue += s.feesDue;

        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create());
        Canvas c = page.getCanvas();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        p.setColor(0xFF0B6E5B);
        c.drawRect(32, 32, PAGE_W - 32, 92, p);
        p.setColor(Color.WHITE); p.setTextSize(17f); p.setFakeBoldText(true);
        c.drawText(clip(safe(repo.institute.name, "Tuition Classes"), 40), 46, 58, p);
        p.setTextSize(10f); p.setFakeBoldText(false);
        c.drawText("Existing Students Roster - " + clip(label, 28) + " (" + list.size() + " students | Total Due: Rs. " + totalDue + ")", 46, 78, p);

        int y = drawRosterHeader(c, p, 114);
        int pageNo = 1;
        for (TuitionRepository.Student s : list) {
            if (y > PAGE_H - 64) {
                p.setColor(0xFF94A3B8); p.setTextSize(8f);
                p.setTextAlign(Paint.Align.CENTER);
                c.drawText("Page " + pageNo + " - PulseWA Tuition CRM", PAGE_W / 2f, PAGE_H - 28, p);
                p.setTextAlign(Paint.Align.LEFT);
                doc.finishPage(page);
                pageNo++;
                page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
                c = page.getCanvas();
                y = drawRosterHeader(c, p, 36);
            }
            p.setColor(Color.WHITE);
            c.drawRect(32, y, PAGE_W - 32, y + 30, p);
            p.setColor(0xFFE3E7E3);
            c.drawLine(32, y + 30, PAGE_W - 32, y + 30, p);

            p.setColor(0xFF0F172A); p.setTextSize(8.5f); p.setFakeBoldText(true);
            c.drawText(safe(s.rollNo, "-"), 40, y + 18, p);
            c.drawText(clip(s.studentName, 20), 95, y + 18, p);
            p.setFakeBoldText(false); p.setTextSize(8f);
            c.drawText(clip(s.parentPhone, 18), 215, y + 18, p);
            c.drawText(clip(repo.studentClassLabel(s), 18), 332, y + 18, p);
            p.setTextAlign(Paint.Align.RIGHT);
            c.drawText("Rs. " + s.monthlyFee, 488, y + 18, p);
            p.setColor(s.feesDue > 0 ? 0xFFC62828 : 0xFF15803D); p.setFakeBoldText(true);
            c.drawText(s.feesDue > 0 ? ("Rs. " + s.feesDue) : "PAID", PAGE_W - 40, y + 18, p);
            p.setTextAlign(Paint.Align.LEFT);
            y += 30;
        }

        p.setColor(0xFF94A3B8); p.setTextSize(8f);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("Page " + pageNo + " - Generated by PulseWA Tuition CRM", PAGE_W / 2f, PAGE_H - 28, p);
        p.setTextAlign(Paint.Align.LEFT);

        doc.finishPage(page);
        File file = outputFile(ctx, "students-roster-" + safe(batchId, "all") + ".pdf");
        try (FileOutputStream out = new FileOutputStream(file)) {
            doc.writeTo(out);
        }
        doc.close();
        return file;
    }

    public static void sharePdf(Context ctx, File file, String title) {
        Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", file);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("application/pdf");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_SUBJECT, title);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(Intent.createChooser(send, title));
    }
}
