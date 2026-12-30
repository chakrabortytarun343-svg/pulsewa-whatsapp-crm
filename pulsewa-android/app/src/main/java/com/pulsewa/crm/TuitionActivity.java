package com.pulsewa.crm;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.pulsewa.crm.data.CrmRepository;
import com.pulsewa.crm.data.PdfGenerator;
import com.pulsewa.crm.data.TuitionRepository;

import java.io.File;
import java.util.List;

public class TuitionActivity extends AppCompatActivity {
    private String activeTab = "students";
    private TextView tvSummary;
    private LinearLayout listContainer;
    private Button tabStu, tabFees, tabExams, tabBatches, tabReceipts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tuition);

        tvSummary = findViewById(R.id.tvTuitionSummary);
        listContainer = findViewById(R.id.tuitionListContainer);
        tabStu = findViewById(R.id.btnTtabStudents);
        tabFees = findViewById(R.id.btnTtabFees);
        tabExams = findViewById(R.id.btnTtabExams);
        tabBatches = findViewById(R.id.btnTtabBatches);
        tabReceipts = findViewById(R.id.btnTtabReceipts);

        findViewById(R.id.btnTuitionBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAdmitStudent).setOnClickListener(v -> showAdmitDialog());
        findViewById(R.id.btnExportStudentsPdf).setOnClickListener(v -> exportRosterPdf("all"));
        findViewById(R.id.btnAddExam).setOnClickListener(v -> showAddExamDialog());
        findViewById(R.id.btnAddBatch).setOnClickListener(v -> showAddBatchDialog());

        tabStu.setOnClickListener(v -> setTab("students"));
        tabFees.setOnClickListener(v -> setTab("fees"));
        tabExams.setOnClickListener(v -> setTab("exams"));
        tabBatches.setOnClickListener(v -> setTab("batches"));
        tabReceipts.setOnClickListener(v -> setTab("receipts"));

        render();
    }

    private void setTab(String tab) {
        activeTab = tab;
        render();
    }

    private void styleTab(Button b, boolean on) {
        b.setBackgroundColor(on ? getColor(R.color.accent) : getColor(R.color.surface));
        b.setTextColor(on ? 0xFFFFFFFF : getColor(R.color.ink_2));
    }

    private void render() {
        TuitionRepository repo = PulseWaApp.tuition();
        tvSummary.setText(repo.students.size() + " students · Due " + CrmRepository.formatINR(repo.totalDue()) + " · " + repo.exams.size() + " exams");

        styleTab(tabStu, "students".equals(activeTab));
        styleTab(tabFees, "fees".equals(activeTab));
        styleTab(tabExams, "exams".equals(activeTab));
        styleTab(tabBatches, "batches".equals(activeTab));
        styleTab(tabReceipts, "receipts".equals(activeTab));

        listContainer.removeAllViews();

        if ("students".equals(activeTab)) {
            for (TuitionRepository.Student s : repo.students) {
                addCard(
                        s.studentName + " (" + s.rollNo + ")",
                        repo.batchName(s.batchId) + " · Parent: " + s.parentName + " · " + s.parentPhone,
                        "Fee: " + CrmRepository.formatINR(s.monthlyFee) + "/mo · Due: " + (s.feesDue > 0 ? CrmRepository.formatINR(s.feesDue) : "PAID"),
                        s.feesDue > 0 ? "Pay & Receipt" : "Group Link",
                        () -> {
                            if (s.feesDue > 0) showPayDialog(s);
                            else openWa(s.parentPhone, repo.buildGroupLinkMessage(repo.findBatch(s.batchId), s));
                        },
                        s.feesDue > 0 ? "Fee Alert" : "PDF Roster",
                        () -> {
                            if (s.feesDue > 0) openWa(s.parentPhone, repo.buildFeeReminder(s));
                            else exportRosterPdf(s.batchId);
                        }
                );
            }
        } else if ("fees".equals(activeTab)) {
            int count = 0;
            for (TuitionRepository.Student s : repo.students) {
                if (s.feesDue <= 0) continue;
                count++;
                addCard(
                        s.studentName + " · " + CrmRepository.formatINR(s.feesDue) + " DUE",
                        repo.batchName(s.batchId) + " · Due: " + s.dueDate,
                        "Parent: " + s.parentPhone,
                        "Record Payment",
                        () -> showPayDialog(s),
                        "Send Fee Alert",
                        () -> openWa(s.parentPhone, repo.buildFeeReminder(s))
                );
            }
            if (count == 0) addNote("All tuition fees are paid!");
        } else if ("exams".equals(activeTab)) {
            for (TuitionRepository.Exam e : repo.exams) {
                addCard(
                        e.title,
                        repo.batchName(e.batchId) + " · " + e.date + " · " + e.time,
                        "Marks: " + e.maxMarks + " · Syllabus: " + e.syllabus,
                        "Send Exam Alert",
                        () -> {
                            List<TuitionRepository.Student> list = repo.filterStudents(e.batchId);
                            if (list.isEmpty()) {
                                Toast.makeText(this, "No students in this batch", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            showBatchWaChooser("Exam Alert: " + e.title, list, s -> repo.buildExamAlert(e, s));
                        },
                        null, null
                );
            }
        } else if ("batches".equals(activeTab)) {
            for (TuitionRepository.Batch b : repo.batches) {
                List<TuitionRepository.Student> members = repo.filterStudents(b.id);
                addCard(
                        b.name + " (" + members.size() + " students)",
                        b.subject + " · " + b.schedule + " · " + CrmRepository.formatINR(b.monthlyFee) + "/mo",
                        b.groupLink.isEmpty() ? "No group link set" : b.groupLink,
                        "Send Group Link",
                        () -> {
                            if (members.isEmpty()) {
                                openWa("", repo.buildGroupLinkMessage(b, null));
                            } else {
                                showBatchWaChooser("Send " + b.name + " Link", members, s -> repo.buildGroupLinkMessage(b, s));
                            }
                        },
                        "Batch PDF",
                        () -> exportRosterPdf(b.id)
                );
            }
        } else if ("receipts".equals(activeTab)) {
            for (TuitionRepository.Receipt r : repo.receipts) {
                addCard(
                        r.receiptNo + " · " + r.studentName,
                        ("admission".equals(r.type) ? "ADMISSION" : "FEE") + " · " + r.batchName + " · " + r.dateStr,
                        "Paid: " + CrmRepository.formatINR(r.amountPaid) + " (" + r.paymentMode + ") · Balance: " + CrmRepository.formatINR(r.balanceDue),
                        "Share PDF",
                        () -> shareReceiptPdf(r),
                        "Send WA Text",
                        () -> {
                            TuitionRepository.Student s = null;
                            for (TuitionRepository.Student x : repo.students) if (x.id.equals(r.studentId)) s = x;
                            TuitionRepository.Batch b = s == null ? null : repo.findBatch(s.batchId);
                            openWa(r.parentPhone, repo.buildAdmissionMessage(r, b));
                        }
                );
            }
        }
    }

    private void addNote(String msg) {
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setPadding(16, 24, 16, 24);
        tv.setTextColor(getColor(R.color.muted));
        listContainer.addView(tv);
    }

    private void addCard(String title, String sub, String body, String btn1Label, Runnable btn1, String btn2Label, Runnable btn2) {
        View card = LayoutInflater.from(this).inflate(R.layout.item_account, listContainer, false);
        TextView tvName = card.findViewById(R.id.tvAccName);
        TextView tvMeta = card.findViewById(R.id.tvAccMeta);
        TextView tvBody = card.findViewById(R.id.tvAccPerms);
        card.findViewById(R.id.swAccActive).setVisibility(View.GONE);
        Button b1 = card.findViewById(R.id.btnAccEdit);
        Button b2 = card.findViewById(R.id.btnAccDelete);

        tvName.setText(title);
        tvMeta.setText(sub);
        tvBody.setText(body);

        b1.setText(btn1Label);
        b1.setTextColor(getColor(R.color.accent));
        b1.setOnClickListener(v -> btn1.run());

        if (btn2Label != null && btn2 != null) {
            b2.setVisibility(View.VISIBLE);
            b2.setText(btn2Label);
            b2.setTextColor(getColor(R.color.ink_2));
            b2.setOnClickListener(v -> btn2.run());
        } else {
            b2.setVisibility(View.GONE);
        }
        listContainer.addView(card);
    }

    private interface MsgBuilder {
        String build(TuitionRepository.Student s);
    }

    private void showBatchWaChooser(String title, List<TuitionRepository.Student> list, MsgBuilder builder) {
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            labels[i] = list.get(i).studentName + " (" + list.get(i).parentPhone + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle(title + " · Tap to open WA")
                .setItems(labels, (d, which) -> {
                    TuitionRepository.Student s = list.get(which);
                    openWa(s.parentPhone, builder.build(s));
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showAdmitDialog() {
        TuitionRepository repo = PulseWaApp.tuition();
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_admit_student, null);
        EditText etStu = view.findViewById(R.id.etAdmitStudent);
        EditText etParent = view.findViewById(R.id.etAdmitParent);
        EditText etPhone = view.findViewById(R.id.etAdmitPhone);
        Spinner spBatch = view.findViewById(R.id.spAdmitBatch);
        EditText etAdmFee = view.findViewById(R.id.etAdmitAdmFee);
        EditText etMoFee = view.findViewById(R.id.etAdmitMoFee);
        EditText etPaid = view.findViewById(R.id.etAdmitPaid);
        Spinner spMode = view.findViewById(R.id.spAdmitMode);

        String[] bNames = new String[repo.batches.size()];
        for (int i = 0; i < repo.batches.size(); i++) bNames[i] = repo.batches.get(i).name;
        spBatch.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, bNames));
        spMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"UPI", "Cash", "Bank Transfer"}));

        new AlertDialog.Builder(this)
                .setTitle("New Student Admission")
                .setView(view)
                .setPositiveButton("Admit & Receipt", (d, w) -> {
                    String sName = etStu.getText().toString().trim();
                    String pPhone = etPhone.getText().toString().trim();
                    if (sName.isEmpty() || pPhone.isEmpty()) {
                        Toast.makeText(this, "Enter student name & parent WhatsApp number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    TuitionRepository.Batch b = repo.batches.get(Math.max(0, spBatch.getSelectedItemPosition()));
                    long admFee = parseLong(etAdmFee.getText().toString(), 500);
                    long moFee = parseLong(etMoFee.getText().toString(), b.monthlyFee);
                    long paid = parseLong(etPaid.getText().toString(), admFee + moFee);
                    TuitionRepository.Receipt r = repo.admitStudent(sName, etParent.getText().toString(), pPhone, b.id, admFee, moFee, paid, spMode.getSelectedItem().toString(), "");
                    render();
                    showReceiptSuccess(r, b);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPayDialog(TuitionRepository.Student s) {
        EditText etAmt = new EditText(this);
        etAmt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        etAmt.setText(String.valueOf(s.feesDue > 0 ? s.feesDue : s.monthlyFee));
        etAmt.setPadding(40, 28, 40, 28);
        new AlertDialog.Builder(this)
                .setTitle("Record Fee · " + s.studentName)
                .setMessage("Enter amount received (Rs.):")
                .setView(etAmt)
                .setPositiveButton("Save & Receipt", (d, w) -> {
                    long amt = parseLong(etAmt.getText().toString(), s.feesDue);
                    if (amt <= 0) return;
                    TuitionRepository.Receipt r = PulseWaApp.tuition().recordPayment(s, amt, "UPI");
                    render();
                    showReceiptSuccess(r, PulseWaApp.tuition().findBatch(s.batchId));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddExamDialog() {
        TuitionRepository repo = PulseWaApp.tuition();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 10);
        EditText etTitle = makeInput("Exam title (e.g. Unit Test 2)");
        EditText etSubj = makeInput("Subject");
        EditText etDate = makeInput("Date (YYYY-MM-DD)");
        EditText etTime = makeInput("Time (e.g. 5:00 PM - 6:30 PM)");
        EditText etSyl = makeInput("Syllabus / Chapters");
        Spinner spBatch = new Spinner(this);
        String[] bNames = new String[repo.batches.size() + 1];
        bNames[0] = "All Batches";
        for (int i = 0; i < repo.batches.size(); i++) bNames[i + 1] = repo.batches.get(i).name;
        spBatch.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, bNames));
        box.addView(etTitle); box.addView(spBatch); box.addView(etSubj); box.addView(etDate); box.addView(etTime); box.addView(etSyl);

        new AlertDialog.Builder(this)
                .setTitle("Schedule Exam Alert")
                .setView(box)
                .setPositiveButton("Save Exam", (d, w) -> {
                    if (etTitle.getText().toString().trim().isEmpty()) return;
                    int pos = spBatch.getSelectedItemPosition();
                    String bid = pos == 0 ? "all" : repo.batches.get(pos - 1).id;
                    repo.addExam(etTitle.getText().toString(), bid, etSubj.getText().toString(), etDate.getText().toString(), etTime.getText().toString(), etSyl.getText().toString(), 40);
                    setTab("exams");
                    Toast.makeText(this, "Exam added", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddBatchDialog() {
        TuitionRepository repo = PulseWaApp.tuition();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 10);
        EditText etName = makeInput("Batch name (e.g. Class 11 Chemistry)");
        EditText etSubj = makeInput("Subject");
        EditText etSched = makeInput("Schedule (e.g. Mon/Wed · 4 PM)");
        EditText etFee = makeInput("Monthly Fee (Rs.)");
        etFee.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText etLink = makeInput("WhatsApp Group Link (https://chat.whatsapp.com/...)");
        box.addView(etName); box.addView(etSubj); box.addView(etSched); box.addView(etFee); box.addView(etLink);

        new AlertDialog.Builder(this)
                .setTitle("Add Batch & Group Link")
                .setView(box)
                .setPositiveButton("Save Batch", (d, w) -> {
                    if (etName.getText().toString().trim().isEmpty()) return;
                    repo.addOrUpdateBatch(null, etName.getText().toString(), etSubj.getText().toString(), etSched.getText().toString(), parseLong(etFee.getText().toString(), 2000), etLink.getText().toString());
                    setTab("batches");
                    Toast.makeText(this, "Batch saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showReceiptSuccess(TuitionRepository.Receipt r, TuitionRepository.Batch b) {
        new AlertDialog.Builder(this)
                .setTitle("Success! Receipt " + r.receiptNo)
                .setMessage(PulseWaApp.tuition().buildAdmissionMessage(r, b))
                .setPositiveButton("Share PDF Receipt", (d, w) -> shareReceiptPdf(r))
                .setNeutralButton("Send WA + Group Link", (d, w) -> openWa(r.parentPhone, PulseWaApp.tuition().buildAdmissionMessage(r, b)))
                .setNegativeButton("Done", null)
                .show();
    }

    private void shareReceiptPdf(TuitionRepository.Receipt r) {
        try {
            File pdf = PdfGenerator.generateReceiptPdf(this, PulseWaApp.tuition().institute, r);
            PdfGenerator.sharePdf(this, pdf, "Receipt " + r.receiptNo);
        } catch (Exception e) {
            Toast.makeText(this, "PDF failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void exportRosterPdf(String batchId) {
        try {
            File pdf = PdfGenerator.generateRosterPdf(this, PulseWaApp.tuition(), batchId);
            PdfGenerator.sharePdf(this, pdf, "Students Roster PDF");
        } catch (Exception e) {
            Toast.makeText(this, "Roster PDF failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void openWa(String phone, String msg) {
        String url = CrmRepository.buildWaMeUrl(phone, msg);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "WhatsApp not available", Toast.LENGTH_SHORT).show();
        }
    }

    private EditText makeInput(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        return et;
    }

    private long parseLong(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
