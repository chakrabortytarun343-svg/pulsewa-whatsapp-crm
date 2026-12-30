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
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class TuitionRepository {
    private static final String PREFS = "pulsewa_tuition_prefs";
    private static final String KEY_DATA = "tuition_data_v1";

    public static class Institute {
        public String name = "BrightMinds Tuition Classes";
        public String teacherName = "Prof. Tarun Sharma";
        public String phone = "+91 98200 11000";
        public String address = "2nd Floor, Saraswati Plaza, Main Road";
        public String upiId = "brightminds@upi";
        public int receiptCounter = 1007;
        public int rollCounter = 107;
    }

    public static class Batch {
        public String id, name, subject, schedule, groupLink;
        public long monthlyFee;
    }

    public static class Student {
        public String id, rollNo, studentName, parentName, parentPhone, batchId, dueDate, paymentMode, notes;
        public long monthlyFee, admissionFee, totalPaid, feesDue;
    }

    public static class Receipt {
        public String id, receiptNo, type, studentId, studentName, parentName, parentPhone, rollNo, batchName, paymentMode, notes, dateStr;
        public long admissionFee, tuitionFee, totalFee, amountPaid, balanceDue;
    }

    public static class Exam {
        public String id, title, batchId, subject, date, time, room, syllabus;
        public int maxMarks;
    }

    private final SharedPreferences prefs;
    public Institute institute = new Institute();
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

    public Batch findBatch(String id) {
        for (Batch b : batches) if (b.id.equals(id)) return b;
        return null;
    }

    public String batchName(String batchId) {
        if ("all".equals(batchId)) return "All Batches";
        Batch b = findBatch(batchId);
        return b == null ? "Unassigned" : b.name;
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
        b.monthlyFee = fee;
        b.groupLink = groupLink == null ? "" : groupLink.trim();
        save();
        return b;
    }

    public Receipt admitStudent(String studentName, String parentName, String parentPhone, String batchId,
                                long admissionFee, long monthlyFee, long paidNow, String mode, String notes) {
        Batch b = findBatch(batchId);
        if (b == null && !batches.isEmpty()) b = batches.get(0);

        Student s = new Student();
        s.id = shortId("stu");
        s.rollNo = "BM-" + (institute.rollCounter++);
        s.studentName = studentName.trim();
        s.parentName = parentName == null ? "" : parentName.trim();
        s.parentPhone = parentPhone.trim();
        s.batchId = b == null ? "" : b.id;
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
        r.receiptNo = "RCP-2026-" + (institute.receiptCounter++);
        r.type = "admission";
        r.studentId = s.id;
        r.studentName = s.studentName;
        r.parentName = s.parentName;
        r.parentPhone = s.parentPhone;
        r.rollNo = s.rollNo;
        r.batchName = b == null ? "General Batch" : b.name;
        r.admissionFee = s.admissionFee;
        r.tuitionFee = s.monthlyFee;
        r.totalFee = total;
        r.amountPaid = s.totalPaid;
        r.balanceDue = s.feesDue;
        r.paymentMode = s.paymentMode;
        r.notes = s.notes.isEmpty() ? "Admission confirmed & first month fee" : s.notes;
        r.dateStr = todayReadable();
        receipts.add(0, r);
        save();
        return r;
    }

    public Receipt recordPayment(Student s, long paidNow, String mode) {
        long prevDue = s.feesDue > 0 ? s.feesDue : s.monthlyFee;
        long amt = Math.max(0, paidNow);
        long bal = Math.max(0, prevDue - amt);
        s.totalPaid += amt;
        s.feesDue = bal;
        s.paymentMode = mode == null ? "UPI" : mode;
        if (bal == 0) s.dueDate = dateOffset(30);

        Receipt r = new Receipt();
        r.id = shortId("rcp");
        r.receiptNo = "RCP-2026-" + (institute.receiptCounter++);
        r.type = "fee_payment";
        r.studentId = s.id;
        r.studentName = s.studentName;
        r.parentName = s.parentName;
        r.parentPhone = s.parentPhone;
        r.rollNo = s.rollNo;
        r.batchName = batchName(s.batchId);
        r.admissionFee = 0;
        r.tuitionFee = prevDue;
        r.totalFee = prevDue;
        r.amountPaid = amt;
        r.balanceDue = bal;
        r.paymentMode = s.paymentMode;
        r.notes = "Tuition fee payment received";
        r.dateStr = todayReadable();
        receipts.add(0, r);
        save();
        return r;
    }

    public Exam addExam(String title, String batchId, String subject, String date, String time, String syllabus, int maxMarks) {
        Exam e = new Exam();
        e.id = shortId("ex");
        e.title = title.trim();
        e.batchId = batchId;
        e.subject = subject == null ? "" : subject.trim();
        e.date = date == null || date.isEmpty() ? dateOffset(4) : date.trim();
        e.time = time == null || time.isEmpty() ? "5:00 PM" : time.trim();
        e.room = "Main Hall";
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
        String fallback = batches.isEmpty() ? "" : batches.get(0).id;
        for (Student s : students) {
            if (id.equals(s.batchId)) s.batchId = fallback;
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
        if (name != null && !name.trim().isEmpty()) institute.name = name.trim();
        if (teacher != null) institute.teacherName = teacher.trim();
        if (phone != null) institute.phone = phone.trim();
        if (address != null) institute.address = address.trim();
        if (upiId != null) institute.upiId = upiId.trim();
        save();
    }

    public String buildAdmissionMessage(Receipt r, Batch b) {
        return "Admission Confirmed - " + institute.name + "\n"
                + "Student: " + r.studentName + " (" + r.rollNo + ")\n"
                + "Batch: " + r.batchName + "\n"
                + "Receipt No: " + r.receiptNo + "\n"
                + "Total Fee: Rs. " + r.totalFee + "\n"
                + "Paid: Rs. " + r.amountPaid + " (" + r.paymentMode + ")\n"
                + "Balance Due: Rs. " + r.balanceDue + "\n"
                + (b != null && b.groupLink != null && !b.groupLink.isEmpty()
                        ? "\nJoin your batch WhatsApp group:\n" + b.groupLink : "");
    }

    public String buildFeeReminder(Student s) {
        String parent = (s.parentName == null || s.parentName.isEmpty()) ? "Parent" : s.parentName;
        return "Fee Reminder - " + institute.name + "\n\nDear " + parent
                + ",\nTuition fee of Rs. " + s.feesDue + " is due for "
                + s.studentName + " (" + batchName(s.batchId) + ").\nDue Date: " + s.dueDate
                + "\nUPI ID: " + institute.upiId + "\nThank you, " + institute.teacherName;
    }

    public String buildExamAlert(Exam e, Student s) {
        String syl = (e.syllabus == null || e.syllabus.isEmpty()) ? "As taught in class" : e.syllabus;
        return "Exam Alert - " + institute.name + "\n\nDear " + s.studentName
                + ",\nTest: " + e.title + "\nSubject: " + e.subject
                + "\nDate: " + e.date + " | Time: " + e.time
                + "\nMax Marks: " + e.maxMarks
                + "\nSyllabus: " + syl
                + "\n- " + institute.teacherName;
    }

    public String buildGroupLinkMessage(Batch b, Student s) {
        if (b == null) {
            return "Hello " + (s == null ? "Student/Parent" : s.studentName)
                    + ",\nPlease contact " + institute.name + " for your batch WhatsApp group link.";
        }
        String link = (b.groupLink == null || b.groupLink.isEmpty()) ? "(group link not set yet)" : b.groupLink;
        return "Batch WhatsApp Group - " + institute.name + "\n\nDear "
                + (s == null ? "Student/Parent" : s.studentName)
                + ",\nPlease join the official " + b.name + " WhatsApp group for class notes & timings:\n"
                + link + "\nSchedule: " + (b.schedule == null ? "As notified" : b.schedule);
    }

    private void seed() {
        batches.clear();
        students.clear();
        receipts.clear();
        exams.clear();

        Batch b1 = addSeedBatch("batch_10m", "Class 10 Maths", "Mathematics (CBSE)", "Mon/Wed/Fri · 5:00 PM", 2000, "https://chat.whatsapp.com/InviteClass10Maths");
        Batch b2 = addSeedBatch("batch_12p", "Class 12 Physics", "Physics (Board + JEE)", "Tue/Thu/Sat · 6:00 PM", 3200, "https://chat.whatsapp.com/InviteClass12Physics");
        Batch b3 = addSeedBatch("batch_9s", "Class 9 Science", "Science (Foundation)", "Mon/Wed/Fri · 3:30 PM", 1800, "https://chat.whatsapp.com/InviteClass9Science");

        addSeedStudent("stu_101", "BM-101", "Riya Deshmukh", "Suresh Deshmukh", "+91 98201 44510", b1.id, 2000, 500, 2500, 0, dateOffset(20), "UPI");
        addSeedStudent("stu_102", "BM-102", "Aditya Kulkarni", "Meena Kulkarni", "+91 98112 77820", b1.id, 2000, 500, 500, 2000, dateOffset(-3), "Cash");
        addSeedStudent("stu_103", "BM-103", "Tanvi Joshi", "Prakash Joshi", "+91 99004 22190", b2.id, 3200, 1000, 2600, 1600, dateOffset(2), "UPI");
        addSeedStudent("stu_104", "BM-104", "Karthik Nair", "Vijay Nair", "+91 97654 88102", b2.id, 3200, 1000, 4200, 0, dateOffset(25), "Bank");
        addSeedStudent("stu_105", "BM-105", "Ishaan Verma", "Nitin Verma", "+91 98456 33219", b3.id, 1800, 500, 500, 1800, dateOffset(-1), "Cash");

        Receipt r1 = new Receipt();
        r1.id = "rcp_1001"; r1.receiptNo = "RCP-2026-1001"; r1.type = "admission";
        r1.studentId = "stu_101"; r1.studentName = "Riya Deshmukh"; r1.parentName = "Suresh Deshmukh";
        r1.parentPhone = "+91 98201 44510"; r1.rollNo = "BM-101"; r1.batchName = b1.name;
        r1.admissionFee = 500; r1.tuitionFee = 2000; r1.totalFee = 2500; r1.amountPaid = 2500; r1.balanceDue = 0;
        r1.paymentMode = "UPI"; r1.notes = "Admission confirmed"; r1.dateStr = todayReadable();
        receipts.add(r1);

        Exam ex1 = new Exam();
        ex1.id = "ex_01"; ex1.title = "Trigonometry Unit Test"; ex1.batchId = b1.id; ex1.subject = "Mathematics";
        ex1.date = dateOffset(4); ex1.time = "5:00 PM – 6:30 PM"; ex1.syllabus = "Ch 4 Quadratics, Ch 8 Trigonometry"; ex1.maxMarks = 40;
        exams.add(ex1);

        Exam ex2 = new Exam();
        ex2.id = "ex_02"; ex2.title = "Electrostatics Mock Test"; ex2.batchId = b2.id; ex2.subject = "Physics";
        ex2.date = dateOffset(6); ex2.time = "6:00 PM – 8:00 PM"; ex2.syllabus = "Gauss Law, Capacitance"; ex2.maxMarks = 70;
        exams.add(ex2);

        save();
    }

    private Batch addSeedBatch(String id, String name, String subj, String sched, long fee, String link) {
        Batch b = new Batch();
        b.id = id; b.name = name; b.subject = subj; b.schedule = sched; b.monthlyFee = fee; b.groupLink = link;
        batches.add(b);
        return b;
    }

    private void addSeedStudent(String id, String roll, String name, String parent, String phone, String bid,
                                long mFee, long aFee, long paid, long due, String dueDt, String mode) {
        Student s = new Student();
        s.id = id; s.rollNo = roll; s.studentName = name; s.parentName = parent; s.parentPhone = phone;
        s.batchId = bid; s.monthlyFee = mFee; s.admissionFee = aFee; s.totalPaid = paid; s.feesDue = due;
        s.dueDate = dueDt; s.paymentMode = mode; s.notes = "";
        students.add(s);
    }

    private void load() {
        String raw = prefs.getString(KEY_DATA, null);
        if (raw == null) { seed(); return; }
        try {
            JSONObject root = new JSONObject(raw);
            JSONObject io = root.optJSONObject("institute");
            if (io != null) {
                institute.name = io.optString("name", institute.name);
                institute.teacherName = io.optString("teacherName", institute.teacherName);
                institute.phone = io.optString("phone", institute.phone);
                institute.address = io.optString("address", institute.address);
                institute.upiId = io.optString("upiId", institute.upiId);
                institute.receiptCounter = io.optInt("receiptCounter", 1007);
                institute.rollCounter = io.optInt("rollCounter", 107);
            }
            JSONArray ba = root.optJSONArray("batches");
            if (ba != null) for (int i = 0; i < ba.length(); i++) {
                JSONObject o = ba.getJSONObject(i);
                addSeedBatch(o.optString("id"), o.optString("name"), o.optString("subject"), o.optString("schedule"), o.optLong("monthlyFee"), o.optString("groupLink"));
            }
            JSONArray sa = root.optJSONArray("students");
            if (sa != null) for (int i = 0; i < sa.length(); i++) {
                JSONObject o = sa.getJSONObject(i);
                addSeedStudent(o.optString("id"), o.optString("rollNo"), o.optString("studentName"), o.optString("parentName"), o.optString("parentPhone"), o.optString("batchId"), o.optLong("monthlyFee"), o.optLong("admissionFee"), o.optLong("totalPaid"), o.optLong("feesDue"), o.optString("dueDate"), o.optString("paymentMode", "UPI"));
            }
            JSONArray ra = root.optJSONArray("receipts");
            if (ra != null) for (int i = 0; i < ra.length(); i++) {
                JSONObject o = ra.getJSONObject(i);
                Receipt r = new Receipt();
                r.id = o.optString("id"); r.receiptNo = o.optString("receiptNo"); r.type = o.optString("type");
                r.studentId = o.optString("studentId"); r.studentName = o.optString("studentName");
                r.parentName = o.optString("parentName"); r.parentPhone = o.optString("parentPhone");
                r.rollNo = o.optString("rollNo"); r.batchName = o.optString("batchName");
                r.admissionFee = o.optLong("admissionFee"); r.tuitionFee = o.optLong("tuitionFee");
                r.totalFee = o.optLong("totalFee"); r.amountPaid = o.optLong("amountPaid"); r.balanceDue = o.optLong("balanceDue");
                r.paymentMode = o.optString("paymentMode"); r.notes = o.optString("notes"); r.dateStr = o.optString("dateStr");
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
            if (batches.isEmpty()) seed();
        } catch (JSONException e) {
            seed();
        }
    }

    private void save() {
        try {
            JSONObject root = new JSONObject();
            JSONObject io = new JSONObject();
            io.put("name", institute.name); io.put("teacherName", institute.teacherName);
            io.put("phone", institute.phone); io.put("address", institute.address);
            io.put("upiId", institute.upiId); io.put("receiptCounter", institute.receiptCounter);
            io.put("rollCounter", institute.rollCounter);
            root.put("institute", io);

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
                o.put("monthlyFee", s.monthlyFee); o.put("admissionFee", s.admissionFee);
                o.put("totalPaid", s.totalPaid); o.put("feesDue", s.feesDue); o.put("dueDate", s.dueDate);
                o.put("paymentMode", s.paymentMode);
                sa.put(o);
            }
            root.put("students", sa);

            JSONArray ra = new JSONArray();
            for (Receipt r : receipts) {
                JSONObject o = new JSONObject();
                o.put("id", r.id); o.put("receiptNo", r.receiptNo); o.put("type", r.type);
                o.put("studentId", r.studentId); o.put("studentName", r.studentName); o.put("parentName", r.parentName);
                o.put("parentPhone", r.parentPhone); o.put("rollNo", r.rollNo); o.put("batchName", r.batchName);
                o.put("admissionFee", r.admissionFee); o.put("tuitionFee", r.tuitionFee); o.put("totalFee", r.totalFee);
                o.put("amountPaid", r.amountPaid); o.put("balanceDue", r.balanceDue); o.put("paymentMode", r.paymentMode);
                o.put("notes", r.notes); o.put("dateStr", r.dateStr);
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
