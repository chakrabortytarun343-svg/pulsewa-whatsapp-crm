package com.pulsewa.crm.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class TuitionRepository {
    private static final String PREFS = "pulsewa_tuition_prefs";
    private static final String KEY_DATA = "tuition_data_v1";
    private static final int DATA_VERSION = 2;

    public static class Institute {
        public String name = "";
        public String teacherName = "";
        public String phone = "";
        public String address = "";
        public String upiId = "";
        public int receiptCounter = 1001;
        public int rollCounter = 101;
    }

    public static class ClassFee {
        public String id, className, subject, notes, ownerName;
        public long monthlyFee, admissionFee;
    }

    public static class Batch {
        public String id, name, subject, schedule, groupLink;
        public long monthlyFee;
    }

    public static class Student {
        public String id, rollNo, studentName, parentName, parentPhone, batchId, className, subject, dueDate, paymentMode, notes;
        public long monthlyFee, admissionFee, totalPaid, feesDue;
    }

    public static class Receipt {
        public String id, receiptNo, type, studentId, studentName, parentName, parentPhone, rollNo, batchName, subject, paymentMode, notes, dateStr;
        public String issuedByName, issuedByAddress, issuedBySignature;
        public long admissionFee, tuitionFee, totalFee, amountPaid, balanceDue;
    }

    public static class Exam {
        public String id, title, batchId, subject, date, time, room, syllabus;
        public int maxMarks;
    }

    private final SharedPreferences prefs;
    public Institute institute = new Institute();
    public final List<ClassFee> classFees = new ArrayList<>();
    public final List<Batch> batches = new ArrayList<>();
    public final List<Student> students = new ArrayList<>();
    public final List<Receipt> receipts = new ArrayList<>();
    public final List<Exam> exams = new ArrayList<>();

    public TuitionRepository(Context context) {
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
    }

    private String dateOffset(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, days);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
    }

    private String todayReadable() {
        return new SimpleDateFormat("dd MMM yyyy", Locale.US).format(new Date());
    }

    private String shortId(String p) {
        return p + "_" + UUID.randomUUID().toString().substring(0, 6);
    }

    public ClassFee findClassFee(String id) {
        if (id == null || id.isEmpty()) return null;
        for (ClassFee cf : classFees) if (cf.id.equals(id)) return cf;
        return null;
    }

    public ClassFee addOrUpdateClassFee(String id, String className, String subject, long monthlyFee, long admissionFee, String notes, String ownerName) {
        ClassFee cf = id == null ? null : findClassFee(id);
        if (cf == null) {
            cf = new ClassFee();
            cf.id = shortId("cfee");
            cf.ownerName = ownerName == null ? "" : ownerName.trim();
            classFees.add(0, cf);
        }
        cf.className = className == null ? "" : className.trim();
        cf.subject = subject == null ? "" : subject.trim();
        cf.monthlyFee = Math.max(0, monthlyFee);
        cf.admissionFee = Math.max(0, admissionFee);
        cf.notes = notes == null ? "" : notes.trim();
        save();
        return cf;
    }

    public void deleteClassFee(String id) {
        classFees.removeIf(cf -> cf.id.equals(id));
        save();
    }

    public Batch findBatch(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Batch b : batches) if (b.id.equals(id)) return b;
        return null;
    }

    public String batchName(String batchId) {
        if ("all".equals(batchId)) return "All Batches";
        Batch b = findBatch(batchId);
        return b == null ? "Unassigned" : b.name;
    }

    public String studentClassLabel(Student s) {
        if (s == null) return "Unassigned";
        Batch b = findBatch(s.batchId);
        if (b != null && b.name != null && !b.name.isEmpty()) return b.name;
        if (s.className != null && !s.className.isEmpty()) return s.className;
        return "Unassigned";
    }

    public List<Student> filterStudents(String batchId) {
        if (batchId == null || "all".equals(batchId)) return new ArrayList<>(students);
        List<Student> out = new ArrayList<>();
        for (Student s : students) if (batchId.equals(s.batchId)) out.add(s);
        return out;
    }

    public long totalDue() {
        long sum = 0;
        for (Student s : students) sum += s.feesDue;
        return sum;
    }

    public int dueCount() {
        int n = 0;
        for (Student s : students) if (s.feesDue > 0) n++;
        return n;
    }

    public Batch addOrUpdateBatch(String id, String name, String subject, String schedule, long fee, String groupLink) {
        Batch b = id == null ? null : findBatch(id);
        if (b == null) {
            b = new Batch();
            b.id = shortId("batch");
            batches.add(b);
        }
        b.name = name.trim();
        b.subject = subject == null ? "" : subject.trim();
        b.schedule = schedule == null ? "" : schedule.trim();
        b.monthlyFee = Math.max(0, fee);
        b.groupLink = groupLink == null ? "" : groupLink.trim();
        save();
        return b;
    }

    public Receipt admitStudent(String studentName, String parentName, String parentPhone, String batchId,
                                String className, String subject,
                                long admissionFee, long monthlyFee, long paidNow, String mode, String notes,
                                AuthManager.Account issuer) {
        Batch b = findBatch(batchId);
        String resolvedClass = (className != null && !className.trim().isEmpty())
                ? className.trim()
                : (b != null ? b.name : "General");
        String resolvedSubject = (subject != null && !subject.trim().isEmpty())
                ? subject.trim()
                : (b != null && b.subject != null ? b.subject : "");

        Student s = new Student();
        s.id = shortId("stu");
        s.rollNo = "ST-" + (institute.rollCounter++);
        s.studentName = studentName.trim();
        s.parentName = parentName == null ? "" : parentName.trim();
        s.parentPhone = parentPhone.trim();
        s.batchId = b == null ? "" : b.id;
        s.className = resolvedClass;
        s.subject = resolvedSubject;
        s.admissionFee = Math.max(0, admissionFee);
        s.monthlyFee = Math.max(0, monthlyFee);
        long total = s.admissionFee + s.monthlyFee;
        s.totalPaid = Math.max(0, paidNow);
        s.feesDue = Math.max(0, total - s.totalPaid);
        s.dueDate = dateOffset(s.feesDue > 0 ? 7 : 30);
        s.paymentMode = mode == null ? "UPI" : mode;
        s.notes = notes == null ? "" : notes.trim();
        students.add(0, s);

        Receipt r = new Receipt();
        r.id = shortId("rcp");
        r.receiptNo = "RCP-" + (institute.receiptCounter++);
        r.type = "admission";
        r.studentId = s.id;
        r.studentName = s.studentName;
        r.parentName = s.parentName;
        r.parentPhone = s.parentPhone;
        r.rollNo = s.rollNo;
        r.batchName = b != null ? b.name : resolvedClass;
        r.subject = resolvedSubject;
        r.admissionFee = s.admissionFee;
        r.tuitionFee = s.monthlyFee;
        r.totalFee = total;
        r.amountPaid = s.totalPaid;
        r.balanceDue = s.feesDue;
        r.paymentMode = s.paymentMode;
        r.notes = s.notes.isEmpty() ? "Admission confirmed" : s.notes;
        r.dateStr = todayReadable();
        applyIssuer(r, issuer);
        receipts.add(0, r);
        save();
        return r;
    }

    public Receipt recordPayment(Student s, long paidNow, String mode, AuthManager.Account issuer) {
        long prevDue = s.feesDue > 0 ? s.feesDue : s.monthlyFee;
        long amt = Math.max(0, paidNow);
        long bal = Math.max(0, prevDue - amt);
        s.totalPaid += amt;
        s.feesDue = bal;
        s.paymentMode = mode == null ? "UPI" : mode;
        if (bal == 0) s.dueDate = dateOffset(30);

        Receipt r = new Receipt();
        r.id = shortId("rcp");
        r.receiptNo = "RCP-" + (institute.receiptCounter++);
        r.type = "fee_payment";
        r.studentId = s.id;
        r.studentName = s.studentName;
        r.parentName = s.parentName;
        r.parentPhone = s.parentPhone;
        r.rollNo = s.rollNo;
        r.batchName = studentClassLabel(s);
        r.subject = s.subject == null ? "" : s.subject;
        r.admissionFee = 0;
        r.tuitionFee = prevDue;
        r.totalFee = prevDue;
        r.amountPaid = amt;
        r.balanceDue = bal;
        r.paymentMode = s.paymentMode;
        r.notes = "Tuition fee payment received";
        r.dateStr = todayReadable();
        applyIssuer(r, issuer);
        receipts.add(0, r);
        save();
        return r;
    }

    private void applyIssuer(Receipt r, AuthManager.Account issuer) {
        if (issuer != null) {
            r.issuedByName = (issuer.displayName != null && !issuer.displayName.trim().isEmpty())
                    ? issuer.displayName.trim() : issuer.username;
            r.issuedByAddress = issuer.address == null ? "" : issuer.address.trim();
            r.issuedBySignature = issuer.signatureBase64 == null ? "" : issuer.signatureBase64;
        } else {
            r.issuedByName = institute.teacherName == null ? "" : institute.teacherName;
            r.issuedByAddress = institute.address == null ? "" : institute.address;
            r.issuedBySignature = "";
        }
    }

    public Exam addExam(String title, String batchId, String subject, String date, String time, String syllabus, int maxMarks) {
        Exam e = new Exam();
        e.id = shortId("ex");
        e.title = title.trim();
        e.batchId = batchId;
        e.subject = subject == null ? "" : subject.trim();
        e.date = date == null || date.isEmpty() ? dateOffset(4) : date.trim();
        e.time = time == null || time.isEmpty() ? "5:00 PM" : time.trim();
        e.room = "";
        e.syllabus = syllabus == null ? "" : syllabus.trim();
        e.maxMarks = maxMarks;
        exams.add(0, e);
        save();
        return e;
    }

    public void deleteStudent(String id) {
        students.removeIf(s -> s.id.equals(id));
        save();
    }

    public void deleteExam(String id) {
        exams.removeIf(e -> e.id.equals(id));
        save();
    }

    public void deleteBatch(String id) {
        batches.removeIf(b -> b.id.equals(id));
        for (Student s : students) {
            if (id.equals(s.batchId)) s.batchId = "";
        }
        save();
    }

    public int addMonthlyFeeDue(String batchId) {
        int count = 0;
        for (Student s : students) {
            if (batchId != null && !"all".equals(batchId) && !batchId.equals(s.batchId)) continue;
            if (s.monthlyFee <= 0) continue;
            s.feesDue += s.monthlyFee;
            s.dueDate = dateOffset(7);
            count++;
        }
        save();
        return count;
    }

    public void updateInstitute(String name, String teacher, String phone, String address, String upiId) {
        if (name != null) institute.name = name.trim();
        if (teacher != null) institute.teacherName = teacher.trim();
        if (phone != null) institute.phone = phone.trim();
        if (address != null) institute.address = address.trim();
        if (upiId != null) institute.upiId = upiId.trim();
        save();
    }

    private String brandTitle(String fallback) {
        if (institute.name != null && !institute.name.trim().isEmpty()) return institute.name.trim();
        if (fallback != null && !fallback.trim().isEmpty()) return fallback.trim();
        return "Tuition Classes";
    }

    public String buildAdmissionMessage(Receipt r, Batch b) {
        String brand = brandTitle(r.issuedByName);
        StringBuilder sb = new StringBuilder();
        sb.append("Admission Confirmed - ").append(brand).append("\n");
        if (r.issuedByAddress != null && !r.issuedByAddress.isEmpty()) {
            sb.append(r.issuedByAddress).append("\n");
        }
        sb.append("Student: ").append(r.studentName).append(" (").append(r.rollNo).append(")\n");
        sb.append("Class / Batch: ").append(r.batchName).append("\n");
        if (r.subject != null && !r.subject.isEmpty()) sb.append("Subject: ").append(r.subject).append("\n");
        sb.append("Receipt No: ").append(r.receiptNo).append("\n");
        sb.append("Total Fee: Rs. ").append(r.totalFee).append("\n");
        sb.append("Paid: Rs. ").append(r.amountPaid).append(" (").append(r.paymentMode).append(")\n");
        sb.append("Balance Due: Rs. ").append(r.balanceDue).append("\n");
        if (b != null && b.groupLink != null && !b.groupLink.isEmpty()) {
            sb.append("\nJoin your batch WhatsApp group:\n").append(b.groupLink);
        }
        return sb.toString();
    }

    public String buildFeeReminder(Student s, String issuerName) {
        String brand = brandTitle(issuerName);
        String teacher = (institute.teacherName != null && !institute.teacherName.isEmpty()) ? institute.teacherName : brand;
        String parent = (s.parentName == null || s.parentName.isEmpty()) ? "Parent" : s.parentName;
        StringBuilder sb = new StringBuilder();
        sb.append("Fee Reminder - ").append(brand).append("\n\nDear ").append(parent)
                .append(",\nTuition fee of Rs. ").append(s.feesDue).append(" is due for ")
                .append(s.studentName).append(" (").append(studentClassLabel(s)).append(").\nDue Date: ").append(s.dueDate);
        if (institute.upiId != null && !institute.upiId.isEmpty()) sb.append("\nUPI ID: ").append(institute.upiId);
        sb.append("\nThank you, ").append(teacher);
        return sb.toString();
    }

    public String buildExamAlert(Exam e, Student s, String issuerName) {
        String brand = brandTitle(issuerName);
        String teacher = (institute.teacherName != null && !institute.teacherName.isEmpty()) ? institute.teacherName : brand;
        String syl = (e.syllabus == null || e.syllabus.isEmpty()) ? "As taught in class" : e.syllabus;
        return "Exam Alert - " + brand + "\n\nDear " + s.studentName
                + ",\nTest: " + e.title + "\nSubject: " + e.subject
                + "\nDate: " + e.date + " | Time: " + e.time
                + "\nMax Marks: " + e.maxMarks
                + "\nSyllabus: " + syl
                + "\n- " + teacher;
    }

    public String buildGroupLinkMessage(Batch b, Student s, String issuerName) {
        String brand = brandTitle(issuerName);
        if (b == null) {
            return "Hello " + (s == null ? "Student/Parent" : s.studentName)
                    + ",\nPlease contact " + brand + " for your batch WhatsApp group link.";
        }
        String link = (b.groupLink == null || b.groupLink.isEmpty()) ? "(group link not set yet)" : b.groupLink;
        return "Batch WhatsApp Group - " + brand + "\n\nDear "
                + (s == null ? "Student/Parent" : s.studentName)
                + ",\nPlease join the official " + b.name + " WhatsApp group for class notes & timings:\n"
                + link + "\nSchedule: " + (b.schedule == null || b.schedule.isEmpty() ? "As notified" : b.schedule);
    }

    private void load() {
        classFees.clear();
        batches.clear();
        students.clear();
        receipts.clear();
        exams.clear();

        String raw = prefs.getString(KEY_DATA, null);
        if (raw == null) {
            save();
            return;
        }
        try {
            JSONObject root = new JSONObject(raw);
            int version = root.optInt("version", 1);
            JSONObject io = root.optJSONObject("institute");
            if (io != null) {
                institute.name = io.optString("name", "");
                institute.teacherName = io.optString("teacherName", "");
                institute.phone = io.optString("phone", "");
                institute.address = io.optString("address", "");
                institute.upiId = io.optString("upiId", "");
                institute.receiptCounter = io.optInt("receiptCounter", 1001);
                institute.rollCounter = io.optInt("rollCounter", 101);
            }

            JSONArray cfa = root.optJSONArray("classFees");
            if (cfa != null) for (int i = 0; i < cfa.length(); i++) {
                JSONObject o = cfa.getJSONObject(i);
                ClassFee cf = new ClassFee();
                cf.id = o.optString("id");
                cf.className = o.optString("className");
                cf.subject = o.optString("subject");
                cf.monthlyFee = o.optLong("monthlyFee");
                cf.admissionFee = o.optLong("admissionFee");
                cf.notes = o.optString("notes", "");
                cf.ownerName = o.optString("ownerName", "");
                classFees.add(cf);
            }

            JSONArray ba = root.optJSONArray("batches");
            if (ba != null) for (int i = 0; i < ba.length(); i++) {
                JSONObject o = ba.getJSONObject(i);
                Batch b = new Batch();
                b.id = o.optString("id");
                b.name = o.optString("name");
                b.subject = o.optString("subject");
                b.schedule = o.optString("schedule");
                b.monthlyFee = o.optLong("monthlyFee");
                b.groupLink = o.optString("groupLink");
                batches.add(b);
            }

            JSONArray sa = root.optJSONArray("students");
            if (sa != null) for (int i = 0; i < sa.length(); i++) {
                JSONObject o = sa.getJSONObject(i);
                Student s = new Student();
                s.id = o.optString("id");
                s.rollNo = o.optString("rollNo");
                s.studentName = o.optString("studentName");
                s.parentName = o.optString("parentName");
                s.parentPhone = o.optString("parentPhone");
                s.batchId = o.optString("batchId");
                s.className = o.optString("className", "");
                s.subject = o.optString("subject", "");
                s.monthlyFee = o.optLong("monthlyFee");
                s.admissionFee = o.optLong("admissionFee");
                s.totalPaid = o.optLong("totalPaid");
                s.feesDue = o.optLong("feesDue");
                s.dueDate = o.optString("dueDate");
                s.paymentMode = o.optString("paymentMode", "UPI");
                s.notes = o.optString("notes", "");
                students.add(s);
            }

            JSONArray ra = root.optJSONArray("receipts");
            if (ra != null) for (int i = 0; i < ra.length(); i++) {
                JSONObject o = ra.getJSONObject(i);
                Receipt r = new Receipt();
                r.id = o.optString("id"); r.receiptNo = o.optString("receiptNo"); r.type = o.optString("type");
                r.studentId = o.optString("studentId"); r.studentName = o.optString("studentName");
                r.parentName = o.optString("parentName"); r.parentPhone = o.optString("parentPhone");
                r.rollNo = o.optString("rollNo"); r.batchName = o.optString("batchName");
                r.subject = o.optString("subject", "");
                r.admissionFee = o.optLong("admissionFee"); r.tuitionFee = o.optLong("tuitionFee");
                r.totalFee = o.optLong("totalFee"); r.amountPaid = o.optLong("amountPaid"); r.balanceDue = o.optLong("balanceDue");
                r.paymentMode = o.optString("paymentMode"); r.notes = o.optString("notes"); r.dateStr = o.optString("dateStr");
                r.issuedByName = o.optString("issuedByName", "");
                r.issuedByAddress = o.optString("issuedByAddress", "");
                r.issuedBySignature = o.optString("issuedBySignature", "");
                receipts.add(r);
            }

            JSONArray ea = root.optJSONArray("exams");
            if (ea != null) for (int i = 0; i < ea.length(); i++) {
                JSONObject o = ea.getJSONObject(i);
                Exam e = new Exam();
                e.id = o.optString("id"); e.title = o.optString("title"); e.batchId = o.optString("batchId");
                e.subject = o.optString("subject"); e.date = o.optString("date"); e.time = o.optString("time");
                e.room = o.optString("room"); e.syllabus = o.optString("syllabus"); e.maxMarks = o.optInt("maxMarks", 40);
                exams.add(e);
            }

            // Targeted v2 cleanup: remove pre-seeded sample records without touching real user data
            if (version < DATA_VERSION) {
                Set<String> sampleBatches = new HashSet<>();
                sampleBatches.add("batch_10m"); sampleBatches.add("batch_12p"); sampleBatches.add("batch_9s");
                Set<String> sampleStudents = new HashSet<>();
                for (int i = 101; i <= 106; i++) sampleStudents.add("stu_" + i);
                Set<String> sampleReceipts = new HashSet<>();
                sampleReceipts.add("rcp_1001"); sampleReceipts.add("rcp_1003");
                Set<String> sampleExams = new HashSet<>();
                sampleExams.add("ex_01"); sampleExams.add("ex_02"); sampleExams.add("ex_03");

                batches.removeIf(b -> sampleBatches.contains(b.id));
                students.removeIf(s -> sampleStudents.contains(s.id));
                receipts.removeIf(r -> sampleReceipts.contains(r.id));
                exams.removeIf(e -> sampleExams.contains(e.id));
                if ("BrightMinds Tuition Classes".equals(institute.name)) {
                    institute = new Institute();
                }
                save();
            }
        } catch (JSONException e) {
            save();
        }
    }

    private void save() {
        try {
            JSONObject root = new JSONObject();
            root.put("version", DATA_VERSION);

            JSONObject io = new JSONObject();
            io.put("name", institute.name); io.put("teacherName", institute.teacherName);
            io.put("phone", institute.phone); io.put("address", institute.address);
            io.put("upiId", institute.upiId); io.put("receiptCounter", institute.receiptCounter);
            io.put("rollCounter", institute.rollCounter);
            root.put("institute", io);

            JSONArray cfa = new JSONArray();
            for (ClassFee cf : classFees) {
                JSONObject o = new JSONObject();
                o.put("id", cf.id); o.put("className", cf.className); o.put("subject", cf.subject);
                o.put("monthlyFee", cf.monthlyFee); o.put("admissionFee", cf.admissionFee);
                o.put("notes", cf.notes == null ? "" : cf.notes);
                o.put("ownerName", cf.ownerName == null ? "" : cf.ownerName);
                cfa.put(o);
            }
            root.put("classFees", cfa);

            JSONArray ba = new JSONArray();
            for (Batch b : batches) {
                JSONObject o = new JSONObject();
                o.put("id", b.id); o.put("name", b.name); o.put("subject", b.subject);
                o.put("schedule", b.schedule); o.put("monthlyFee", b.monthlyFee); o.put("groupLink", b.groupLink);
                ba.put(o);
            }
            root.put("batches", ba);

            JSONArray sa = new JSONArray();
            for (Student s : students) {
                JSONObject o = new JSONObject();
                o.put("id", s.id); o.put("rollNo", s.rollNo); o.put("studentName", s.studentName);
                o.put("parentName", s.parentName); o.put("parentPhone", s.parentPhone); o.put("batchId", s.batchId);
                o.put("className", s.className == null ? "" : s.className);
                o.put("subject", s.subject == null ? "" : s.subject);
                o.put("monthlyFee", s.monthlyFee); o.put("admissionFee", s.admissionFee);
                o.put("totalPaid", s.totalPaid); o.put("feesDue", s.feesDue); o.put("dueDate", s.dueDate);
                o.put("paymentMode", s.paymentMode);
                o.put("notes", s.notes == null ? "" : s.notes);
                sa.put(o);
            }
            root.put("students", sa);

            JSONArray ra = new JSONArray();
            for (Receipt r : receipts) {
                JSONObject o = new JSONObject();
                o.put("id", r.id); o.put("receiptNo", r.receiptNo); o.put("type", r.type);
                o.put("studentId", r.studentId); o.put("studentName", r.studentName); o.put("parentName", r.parentName);
                o.put("parentPhone", r.parentPhone); o.put("rollNo", r.rollNo); o.put("batchName", r.batchName);
                o.put("subject", r.subject == null ? "" : r.subject);
                o.put("admissionFee", r.admissionFee); o.put("tuitionFee", r.tuitionFee); o.put("totalFee", r.totalFee);
                o.put("amountPaid", r.amountPaid); o.put("balanceDue", r.balanceDue); o.put("paymentMode", r.paymentMode);
                o.put("notes", r.notes); o.put("dateStr", r.dateStr);
                o.put("issuedByName", r.issuedByName == null ? "" : r.issuedByName);
                o.put("issuedByAddress", r.issuedByAddress == null ? "" : r.issuedByAddress);
                o.put("issuedBySignature", r.issuedBySignature == null ? "" : r.issuedBySignature);
                ra.put(o);
            }
            root.put("receipts", ra);

            JSONArray ea = new JSONArray();
            for (Exam e : exams) {
                JSONObject o = new JSONObject();
                o.put("id", e.id); o.put("title", e.title); o.put("batchId", e.batchId);
                o.put("subject", e.subject); o.put("date", e.date); o.put("time", e.time);
                o.put("room", e.room); o.put("syllabus", e.syllabus); o.put("maxMarks", e.maxMarks);
                ea.put(o);
            }
            root.put("exams", ea);
            prefs.edit().putString(KEY_DATA, root.toString()).apply();
        } catch (JSONException ignored) {}
    }
}
