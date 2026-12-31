package com.pulsewa.crm;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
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
import com.pulsewa.crm.ui.EdgeToEdgeUtil;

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
        if (PulseWaApp.auth().getCurrentUser() == null) {
            startActivity(new android.content.Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_tuition);
        EdgeToEdgeUtil.applySystemBarPadding(this);
        PulseWaApp.auth().touchSession();

        tvSummary = findViewById(R.id.tvTuitionSummary);
        listContainer = findViewById(R.id.tuitionListContainer);
        tabStu = findViewById(R.id.btnTtabStudents);
        tabFees = findViewById(R.id.btnTtabFees);
        tabExams = findViewById(R.id.btnTtabExams);
        tabBatches = findViewById(R.id.btnTtabBatches);
        tabReceipts = findViewById(R.id.btnTtabReceipts);

        findViewById(R.id.btnTuitionBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAdmitStudent).setOnClickListener(v -> showAdmitDialog());
        findViewById(R.id.btnExportStudentsPdf).setOnClickListener(v -> showBatchPdfChooser());
        findViewById(R.id.btnAddExam).setOnClickListener(v -> showAddExamDialog());
        findViewById(R.id.btnAddBatch).setOnClickListener(v -> showBatchDialog(null));

        tabStu.setOnClickListener(v -> setTab("students"));
        tabFees.setOnClickListener(v -> setTab("fees"));
        tabExams.setOnClickListener(v -> setTab("exams"));
        tabBatches.setOnClickListener(v -> setTab("batches"));
        tabReceipts.setOnClickListener(v -> setTab("receipts"));

        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (PulseWaApp.auth().getCurrentUser() == null) {
            startActivity(new android.content.Intent(this, LoginActivity.class));
            finish();
            return;
        }
        PulseWaApp.auth().touchSession();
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
            addInlineActionRow("+ Add Monthly Fee Due", () -> new AlertDialog.Builder(this)
                    .setTitle("Add Monthly Fee Cycle?")
                    .setMessage("Adds 1 month's tuition fee due to every student.")
                    .setPositiveButton("Add Dues", (d, w) -> {
                        int n = repo.addMonthlyFeeDue("all");
                        render();
                        Toast.makeText(this, "Added monthly fee to " + n + " students", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Cancel", null)
                    .show());

            for (TuitionRepository.Student s : repo.students) {
                TuitionRepository.Batch b = repo.findBatch(s.batchId);
                addCard(
                        s.studentName + " (" + s.rollNo + ")",
                        repo.batchName(s.batchId) + " · Parent: " + (s.parentName.isEmpty() ? "-" : s.parentName) + " · " + s.parentPhone,
                        "Fee: " + CrmRepository.formatINR(s.monthlyFee) + "/mo · Due: " + (s.feesDue > 0 ? CrmRepository.formatINR(s.feesDue) : "PAID"),
                        s.feesDue > 0 ? "Pay & Receipt" : "Group Link",
                        () -> {
                            if (s.feesDue > 0) showPayDialog(s);
                            else openWa(s.parentPhone, repo.buildGroupLinkMessage(b, s));
                        },
                        s.feesDue > 0 ? "Fee Alert" : "Remove",
                        () -> {
                            if (s.feesDue > 0) openWa(s.parentPhone, repo.buildFeeReminder(s));
                            else confirmDelete("Remove " + s.studentName + "?", () -> { repo.deleteStudent(s.id); render(); });
                        },
                        () -> confirmDelete("Remove " + s.studentName + "?", () -> { repo.deleteStudent(s.id); render(); })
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
                        () -> openWa(s.parentPhone, repo.buildFeeReminder(s)),
                        null
                );
            }
            if (count == 0) addNote("All tuition fees are paid!");
        } else if ("exams".equals(activeTab)) {
            for (TuitionRepository.Exam e : repo.exams) {
                addCard(
                        e.title,
                        repo.batchName(e.batchId) + " · " + e.date + " · " + e.time,
                        "Marks: " + e.maxMarks + " · Syllabus: " + (e.syllabus.isEmpty() ? "As taught" : e.syllabus),
                        "Send Exam Alert",
                        () -> {
                            List<TuitionRepository.Student> list = repo.filterStudents(e.batchId);
                            if (list.isEmpty()) {
                                Toast.makeText(this, "No students in this batch", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            showBatchWaChooser("Exam Alert: " + e.title, list, s -> repo.buildExamAlert(e, s));
                        },
                        "Delete",
                        () -> confirmDelete("Delete exam \"" + e.title + "\"?", () -> { repo.deleteExam(e.id); render(); }),
                        null
                );
            }
            if (repo.exams.isEmpty()) addNote("No exams scheduled yet. Tap + Exam above.");
        } else if ("batches".equals(activeTab)) {
            for (TuitionRepository.Batch b : repo.batches) {
                List<TuitionRepository.Student> members = repo.filterStudents(b.id);
                addCard(
                        b.name + " (" + members.size() + " students)",
                        b.subject + " · " + b.schedule + " · " + CrmRepository.formatINR(b.monthlyFee) + "/mo",
                        b.groupLink.isEmpty() ? "No group link set — long-press or edit" : b.groupLink,
                        "Send Group Link",
                        () -> {
                            if (members.isEmpty()) {
                                openWa("", repo.buildGroupLinkMessage(b, null));
                            } else {
                                showBatchWaChooser("Send " + b.name + " Link", members, s -> repo.buildGroupLinkMessage(b, s));
                            }
                        },
                        "Edit / PDF",
                        () -> new AlertDialog.Builder(this)
                                .setTitle(b.name)
                                .setItems(new String[]{"Edit Batch & Group Link", "Export Batch Roster PDF", "Delete Batch"}, (d, which) -> {
                                    if (which == 0) showBatchDialog(b);
                                    else if (which == 1) exportRosterPdf(b.id);
                                    else confirmDelete("Delete batch " + b.name + "?", () -> { repo.deleteBatch(b.id); render(); });
                                })
                                .show(),
                        () -> showBatchDialog(b)
                );
            }
        } else if ("receipts".equals(activeTab)) {
            addInlineActionRow("Edit Institute Profile (for PDFs)", this::showInstituteDialog);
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
                        },
                        null
                );
            }
        }
    }

    private void addInlineActionRow(String label, Runnable action) {
        Button b = new Button(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);
        b.setTextSize(12f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, 12);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        listContainer.addView(b);
    }

    private void addNote(String msg) {
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setPadding(16, 24, 16, 24);
        tv.setTextColor(getColor(R.color.muted));
        listContainer.addView(tv);
    }

    private void confirmDelete(String title, Runnable onConfirm) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setPositiveButton("Delete", (d, w) -> {
                    onConfirm.run();
                    Toast.makeText(this, "Removed", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addCard(String title, String sub, String body, String btn1Label, Runnable btn1,
                         String btn2Label, Runnable btn2, Runnable onLongPress) {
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
            b2.setTextColor("Delete".equals(btn2Label) || "Remove".equals(btn2Label)
                    ? getColor(R.color.danger) : getColor(R.color.ink_2));
            b2.setOnClickListener(v -> btn2.run());
        } else {
            b2.setVisibility(View.GONE);
        }

        if (onLongPress != null) {
            card.setOnLongClickListener(v -> {
                onLongPress.run();
                return true;
            });
        }
        listContainer.addView(card);
    }

    private interface MsgBuilder {
        String build(TuitionRepository.Student s);
    }

    private void showBatchPdfChooser() {
        TuitionRepository repo = PulseWaApp.tuition();
        String[] opts = new String[repo.batches.size() + 1];
        opts[0] = "All Batches (" + repo.students.size() + " students)";
        for (int i = 0; i < repo.batches.size(); i++) {
            TuitionRepository.Batch b = repo.batches.get(i);
            opts[i + 1] = b.name + " (" + repo.filterStudents(b.id).size() + " students)";
        }
        new AlertDialog.Builder(this)
                .setTitle("Export Students Roster PDF")
                .setItems(opts, (d, which) -> exportRosterPdf(which == 0 ? "all" : repo.batches.get(which - 1).id))
                .show();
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
        if (repo.batches.isEmpty()) {
            Toast.makeText(this, "Create a batch first using + Batch Link", Toast.LENGTH_SHORT).show();
            return;
        }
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

        spBatch.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                TuitionRepository.Batch sel = repo.batches.get(pos);
                long adm = parseLong(etAdmFee.getText().toString(), 500);
                etMoFee.setText(String.valueOf(sel.monthlyFee));
                etPaid.setText(String.valueOf(adm + sel.monthlyFee));
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        new AlertDialog.Builder(this)
                .setTitle("New Student Admission")
                .setView(view)
                .setPositiveButton("Admit & Receipt", (d, w) -> {
                    String sName = etStu.getText().toString().trim();
                    String pPhone = etPhone.getText().toString().trim();
                    if (sName.isEmpty() || pPhone.replaceAll("\\D", "").length() < 8) {
                        Toast.makeText(this, "Enter valid student name & parent WhatsApp number", Toast.LENGTH_SHORT).show();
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
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 10);

        EditText etAmt = new EditText(this);
        etAmt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        etAmt.setHint("Amount received (Rs.)");
        etAmt.setText(String.valueOf(s.feesDue > 0 ? s.feesDue : s.monthlyFee));

        Spinner spMode = new Spinner(this);
        spMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"UPI", "Cash", "Bank Transfer"}));

        box.addView(etAmt);
        box.addView(spMode);

        new AlertDialog.Builder(this)
                .setTitle("Record Fee · " + s.studentName)
                .setView(box)
                .setPositiveButton("Save & Receipt", (d, w) -> {
                    long amt = parseLong(etAmt.getText().toString(), s.feesDue);
                    if (amt <= 0) return;
                    TuitionRepository.Receipt r = PulseWaApp.tuition().recordPayment(s, amt, spMode.getSelectedItem().toString());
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

    private void showBatchDialog(TuitionRepository.Batch existing) {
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
        if (existing != null) {
            etName.setText(existing.name);
            etSubj.setText(existing.subject);
            etSched.setText(existing.schedule);
            etFee.setText(String.valueOf(existing.monthlyFee));
            etLink.setText(existing.groupLink);
        }
        box.addView(etName); box.addView(etSubj); box.addView(etSched); box.addView(etFee); box.addView(etLink);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Add Batch & Group Link" : "Edit " + existing.name)
                .setView(box)
                .setPositiveButton("Save Batch", (d, w) -> {
                    if (etName.getText().toString().trim().isEmpty()) return;
                    repo.addOrUpdateBatch(existing == null ? null : existing.id, etName.getText().toString(),
                            etSubj.getText().toString(), etSched.getText().toString(),
                            parseLong(etFee.getText().toString(), 2000), etLink.getText().toString());
                    setTab("batches");
                    Toast.makeText(this, "Batch saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showInstituteDialog() {
        TuitionRepository repo = PulseWaApp.tuition();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 10);
        EditText etName = makeInput("Institute / Tuition Name"); etName.setText(repo.institute.name);
        EditText etTeacher = makeInput("Teacher Name"); etTeacher.setText(repo.institute.teacherName);
        EditText etPhone = makeInput("Phone"); etPhone.setText(repo.institute.phone);
        EditText etAddr = makeInput("Address"); etAddr.setText(repo.institute.address);
        EditText etUpi = makeInput("UPI ID"); etUpi.setText(repo.institute.upiId);
        box.addView(etName); box.addView(etTeacher); box.addView(etPhone); box.addView(etAddr); box.addView(etUpi);

        new AlertDialog.Builder(this)
                .setTitle("Institute Profile (PDF Header)")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    repo.updateInstitute(etName.getText().toString(), etTeacher.getText().toString(),
                            etPhone.getText().toString(), etAddr.getText().toString(), etUpi.getText().toString());
                    Toast.makeText(this, "Institute info saved", Toast.LENGTH_SHORT).show();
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
            long val = Long.parseLong(s.trim());
            return Math.max(0, val);
        } catch (Exception e) {
            return fallback;
        }
    }
}
