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

    private static File outputFile(Context ctx, String name) {
        File dir = new File(ctx.getCacheDir(), "pdfs");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, name);
    }

    public static File generateReceiptPdf(Context ctx, TuitionRepository.Institute inst, TuitionRepository.Receipt r) throws Exception {
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create());
        Canvas c = page.getCanvas();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Header
        p.setColor(0xFF008069);
        c.drawRect(36, 36, PAGE_W - 36, 122, p);
        p.setColor(Color.WHITE);
        p.setTextSize(20f);
        p.setFakeBoldText(true);
        c.drawText(inst.name, 52, 70, p);
        p.setTextSize(11f);
        p.setFakeBoldText(false);
        c.drawText(inst.teacherName + "  |  " + inst.phone, 52, 92, p);
        c.drawText(inst.address, 52, 108, p);

        // Receipt badge
        p.setColor(0xFF005C4B);
        c.drawRoundRect(PAGE_W - 178, 52, PAGE_W - 50, 104, 8, 8, p);
        p.setColor(0xFFE6F4F0);
        p.setTextSize(9f);
        p.setFakeBoldText(true);
        c.drawText("admission".equals(r.type) ? "ADMISSION RECEIPT" : "FEE RECEIPT", PAGE_W - 166, 71, p);
        p.setColor(Color.WHITE);
        p.setTextSize(11.5f);
        c.drawText(r.receiptNo, PAGE_W - 166, 90, p);

        // Student Info Box
        int y = 152;
        p.setColor(0xFF111B21);
        p.setTextSize(14f);
        p.setFakeBoldText(true);
        c.drawText("admission".equals(r.type) ? "Admission Confirmed - Official Receipt" : "Tuition Fee Payment Receipt", 36, y, p);
        p.setColor(0xFF667781);
        p.setTextSize(10f);
        p.setFakeBoldText(false);
        c.drawText("Date: " + r.dateStr, PAGE_W - 145, y, p);

        y += 18;
        p.setColor(0xFFF4F6F4);
        c.drawRoundRect(36, y, PAGE_W - 36, y + 84, 8, 8, p);
        p.setColor(0xFF667781); p.setTextSize(9f); p.setFakeBoldText(true);
        c.drawText("STUDENT", 52, y + 20, p);
        c.drawText("ROLL NO.", 255, y + 20, p);
        c.drawText("BATCH", 375, y + 20, p);
        c.drawText("PARENT", 52, y + 54, p);
        c.drawText("WHATSAPP", 255, y + 54, p);
        c.drawText("MODE", 375, y + 54, p);

        p.setColor(0xFF111B21); p.setTextSize(11f);
        c.drawText(r.studentName, 52, y + 36, p);
        c.drawText(r.rollNo, 255, y + 36, p);
        c.drawText(r.batchName, 375, y + 36, p);
        p.setFakeBoldText(false);
        c.drawText(r.parentName.isEmpty() ? "-" : r.parentName, 52, y + 70, p);
        c.drawText(r.parentPhone, 255, y + 70, p);
        c.drawText(r.paymentMode, 375, y + 70, p);

        // Breakdown table
        y += 110;
        p.setColor(0xFF111B21);
        c.drawRect(36, y, PAGE_W - 36, y + 28, p);
        p.setColor(Color.WHITE); p.setTextSize(10f); p.setFakeBoldText(true);
        c.drawText("DESCRIPTION", 52, y + 18, p);
        c.drawText("AMOUNT", PAGE_W - 102, y + 18, p);
        y += 28;

        if (r.admissionFee > 0) {
            y = drawLineItem(c, p, y, "Admission & Registration Fee", "Rs. " + r.admissionFee);
        }
        if (r.tuitionFee > 0) {
            y = drawLineItem(c, p, y, "Tuition Fee (" + r.batchName + ")", "Rs. " + r.tuitionFee);
        }

        // Summary box
        y += 20;
        p.setColor(0xFFF4F6F4);
        c.drawRoundRect(PAGE_W - 250, y, PAGE_W - 36, y + 88, 8, 8, p);
        p.setColor(0xFF3B4A54); p.setTextSize(10.5f); p.setFakeBoldText(false);
        c.drawText("Total Fee:", PAGE_W - 234, y + 24, p);
        c.drawText("Rs. " + r.totalFee, PAGE_W - 115, y + 24, p);
        p.setColor(0xFF008069); p.setFakeBoldText(true);
        c.drawText("Amount Paid:", PAGE_W - 234, y + 48, p);
        c.drawText("Rs. " + r.amountPaid, PAGE_W - 115, y + 48, p);
        p.setColor(r.balanceDue > 0 ? 0xFFC62828 : 0xFF15803D);
        c.drawText("Balance Due:", PAGE_W - 234, y + 72, p);
        c.drawText("Rs. " + r.balanceDue, PAGE_W - 115, y + 72, p);

        // Status stamp
        p.setColor(r.balanceDue == 0 ? 0xFFE6F4F0 : 0xFFFEF3C7);
        c.drawRoundRect(36, y + 14, 195, y + 66, 8, 8, p);
        p.setColor(r.balanceDue == 0 ? 0xFF008069 : 0xFFB45309);
        p.setTextSize(13f); p.setFakeBoldText(true);
        c.drawText(r.balanceDue == 0 ? "PAID IN FULL" : "PARTIAL PAID", 60, y + 40, p);
        p.setTextSize(9f); p.setFakeBoldText(false);
        c.drawText("UPI: " + inst.upiId, 60, y + 56, p);

        // Signature
        y += 150;
        p.setColor(0xFF94A3B8);
        c.drawLine(PAGE_W - 200, y, PAGE_W - 36, y, p);
        p.setColor(0xFF3B4A54); p.setTextSize(10f);
        c.drawText("Authorized Signature", PAGE_W - 170, y + 16, p);
        p.setColor(0xFF667781); p.setTextSize(9f);
        c.drawText(inst.teacherName, PAGE_W - 170, y + 30, p);

        doc.finishPage(page);
        File file = outputFile(ctx, r.receiptNo + ".pdf");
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
        c.drawText(label, 52, y + 20, p);
        p.setFakeBoldText(true);
        c.drawText(amt, PAGE_W - 102, y + 20, p);
        return y + 32;
    }

    public static File generateRosterPdf(Context ctx, TuitionRepository repo, String batchId) throws Exception {
        List<TuitionRepository.Student> list = repo.filterStudents(batchId);
        String label = repo.batchName(batchId);
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create());
        Canvas c = page.getCanvas();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        p.setColor(0xFF008069);
        c.drawRect(32, 32, PAGE_W - 32, 92, p);
        p.setColor(Color.WHITE); p.setTextSize(17f); p.setFakeBoldText(true);
        c.drawText(repo.institute.name, 46, 60, p);
        p.setTextSize(10f); p.setFakeBoldText(false);
        c.drawText("Existing Students Roster - " + label + " (" + list.size() + " students)", 46, 78, p);

        int y = 114;
        p.setColor(0xFF111B21);
        c.drawRect(32, y, PAGE_W - 32, y + 24, p);
        p.setColor(Color.WHITE); p.setTextSize(8.5f); p.setFakeBoldText(true);
        c.drawText("ROLL", 40, y + 15, p);
        c.drawText("STUDENT", 95, y + 15, p);
        c.drawText("PARENT / PHONE", 215, y + 15, p);
        c.drawText("BATCH", 350, y + 15, p);
        c.drawText("FEE", 450, y + 15, p);
        c.drawText("DUE", 508, y + 15, p);
        y += 24;

        int pageNo = 1;
        for (TuitionRepository.Student s : list) {
            if (y > PAGE_H - 60) {
                doc.finishPage(page);
                pageNo++;
                page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create());
                c = page.getCanvas();
                y = 40;
            }
            p.setColor(Color.WHITE);
            c.drawRect(32, y, PAGE_W - 32, y + 30, p);
            p.setColor(0xFFE3E7E3);
            c.drawLine(32, y + 30, PAGE_W - 32, y + 30, p);

            p.setColor(0xFF111B21); p.setTextSize(8.5f); p.setFakeBoldText(true);
            c.drawText(s.rollNo, 40, y + 18, p);
            c.drawText(s.studentName, 95, y + 18, p);
            p.setFakeBoldText(false); p.setTextSize(8f);
            c.drawText(s.parentPhone, 215, y + 18, p);
            c.drawText(repo.batchName(s.batchId), 350, y + 18, p);
            c.drawText("Rs." + s.monthlyFee, 450, y + 18, p);
            p.setColor(s.feesDue > 0 ? 0xFFC62828 : 0xFF15803D); p.setFakeBoldText(true);
            c.drawText(s.feesDue > 0 ? ("Rs." + s.feesDue) : "PAID", 508, y + 18, p);
            y += 30;
        }

        doc.finishPage(page);
        File file = outputFile(ctx, "students-roster-" + batchId + ".pdf");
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
