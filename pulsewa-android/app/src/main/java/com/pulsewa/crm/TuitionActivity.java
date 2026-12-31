package com.pulsewa.crm;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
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

import com.pulsewa.crm.data.AuthManager;
import com.pulsewa.crm.data.CrmRepository;
import com.pulsewa.crm.data.PdfGenerator;
import com.pulsewa.crm.data.TuitionRepository;
import com.pulsewa.crm.ui.DialogUi;
import com.pulsewa.crm.ui.EdgeToEdgeUtil;

import java.io.File;
import java.util.List;

public class TuitionActivity extends AppCompatActivity {
    private String activeTab = "students";
    private TextView tvSummary;
    private LinearLayout listContainer;
    private Button tabStu, tabFees, tabClassFees, tabExams, tabBatches, tabReceipts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (PulseWaApp.auth().getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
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
        tabClassFees = findViewById(R.id.btnTtabClassFees);
        tabExams = findViewById(R.id.btnTtabExams);
        tabBatches = findViewById(R.id.btnTtabBatches);
        tabReceipts = findViewById(R.id.btnTtabReceipts);

        findViewById(R.id.btnTuitionBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnAdmitStudent).setOnClickListener(v -> showAdmitDialog());
        findViewById(R.id.btnAddClassFee).setOnClickListener(v -> showClassFeeDialog(null));
        findViewById(R.id.btnExportStudentsPdf).setOnClickListener(v -> showBatchPdfChooser());
        findViewById(R.id.btnAddExam).setOnClickListener(v -> showAddExamDialog());
        findViewById(R.id.btnAddBatch).setOnClickListener(v -> showBatchDialog(null));

        tabStu.setOnClickListener(v -> setTab("students"));
        tabFees.setOnClickListener(v -> setTab("fees"));
        tabClassFees.setOnClickListener(v -> setTab("classfees"));
        tabExams.setOnClickListener(v -> setTab("exams"));
        tabBatches.setOnClickListener(v -> setTab("batches"));
        tabReceipts.setOnClickListener(v -> setTab("receipts"));

        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (PulseWaApp.auth().getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        PulseWaApp.auth().touchSession();
    }

    private String currentIssuerName() {
        AuthManager.Account u = PulseWaApp.auth().getCurrentUser();
        if (u == null) return "";
        return (u.displayName != null && !u.displayName.trim().isEmpty()) ? u.displayName : u.username;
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
        tvSummary.setText(repo.students.size() + " students · Due " + CrmRepository.formatINR(repo.totalDue())
                + " · " + repo.classFees.size() + " fee plans");

        styleTab(tabStu, "students".equals(activeTab));
        styleTab(tabFees, "fees".equals(activeTab));
        styleTab(tabClassFees, "classfees".equals(activeTab));
        styleTab(tabExams, "exams".equals(activeTab));
        styleTab(tabBatches, "batches".equals(activeTab));
        styleTab(tabReceipts, "receipts".equals(activeTab));

        listContainer.removeAllViews();

        if ("students".equals(activeTab)) {
            if (!repo.students.isEmpty()) {
                addInlineActionRow("+ Add Monthly Fee Due", () -> DialogUi.styledBuilder(this)
                        .setTitle("Add Monthly Fee Cycle?")
                        .setMessage("Adds 1 month's tuition fee due to every student.")
                        .setPositiveButton("Add Dues", (d, w) -> {
                            int n = repo.addMonthlyFeeDue("all");
                            render();
                            Toast.makeText(this, "Added monthly fee to " + n + " students", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show());
            }

            for (TuitionRepository.Student s : repo.students) {
                TuitionRepository.Batch b = repo.findBatch(s.batchId);
                String subj = (s.subject == null || s.subject.isEmpty()) ? "" : (" · " + s.subject);
                addCard(
                        s.studentName + " (" + s.rollNo + ")",
                        repo.studentClassLabel(s) + subj + "\nParent: " + (s.parentName.isEmpty() ? "-" : s.parentName) + " · " + s.parentPhone,
                        "Fee: " + CrmRepository.formatINR(s.monthlyFee) + "/mo · Due: " + (s.feesDue > 0 ? CrmRepository.formatINR(s.feesDue) : "PAID"),
                        s.feesDue > 0 ? "Pay & Receipt" : "Group Link",
                        () -> {
                            if (s.feesDue > 0) showPayDialog(s);
                            else openWa(s.parentPhone, repo.buildGroupLinkMessage(b, s, currentIssuerName()));
                        },
                        s.feesDue > 0 ? "Fee Alert" : "Remove",
                        () -> {
                            if (s.feesDue > 0) openWa(s.parentPhone, repo.buildFeeReminder(s, currentIssuerName()));
                            else confirmDelete("Remove " + s.studentName + "?", () -> { repo.deleteStudent(s.id); render(); });
                        },
                        () -> confirmDelete("Remove " + s.studentName + "?", () -> { repo.deleteStudent(s.id); render(); })
                );
            }
            if (repo.students.isEmpty()) {
                addNote("No students added yet. Tap + Admit above to admit your first student (you can add class fees first too!).");
            }
        } else if ("fees".equals(activeTab)) {
            int count = 0;
            for (TuitionRepository.Student s : repo.students) {
                if (s.feesDue <= 0) continue;
                count++;
                addCard(
                        s.studentName + " · " + CrmRepository.formatINR(s.feesDue) + " DUE",
                        repo.studentClassLabel(s) + " · Due: " + s.dueDate,
                        "Parent: " + s.parentPhone,
                        "Record Payment",
                        () -> showPayDialog(s),
                        "Send Fee Alert",
                        () -> openWa(s.parentPhone, repo.buildFeeReminder(s, currentIssuerName())),
                        null
                );
            }
            if (count == 0) addNote("No pending tuition dues.");
        } else if ("classfees".equals(activeTab)) {
            addInlineActionRow("+ Add Class-Wise Fee & Subject", () -> showClassFeeDialog(null));
            for (TuitionRepository.ClassFee cf : repo.classFees) {
                String body = "Monthly Fee: " + CrmRepository.formatINR(cf.monthlyFee)
                        + (cf.admissionFee > 0 ? " · Admission: " + CrmRepository.formatINR(cf.admissionFee) : "")
                        + (cf.notes != null && !cf.notes.isEmpty() ? "\n" + cf.notes : "");
                addCard(
                        cf.className + " · " + cf.subject,
                        cf.ownerName == null || cf.ownerName.isEmpty() ? "Class fee plan" : ("Added by " + cf.ownerName),
                        body,
                        "Edit",
                        () -> showClassFeeDialog(cf),
                        "Delete",
                        () -> confirmDelete("Delete " + cf.className + " · " + cf.subject + "?", () -> { repo.deleteClassFee(cf.id); render(); }),
                        () -> showClassFeeDialog(cf)
                );
            }
            if (repo.classFees.isEmpty()) {
                addNote("No class-wise tuition fees added yet. Tap + Class Fee above to add your classes, subjects, and fees.");
            }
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
                            showBatchWaChooser("Exam Alert: " + e.title, list, s -> repo.buildExamAlert(e, s, currentIssuerName()));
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
                        b.subject + (b.schedule.isEmpty() ? "" : " · " + b.schedule) + " · " + CrmRepository.formatINR(b.monthlyFee) + "/mo",
                        b.groupLink.isEmpty() ? "No group link set — tap Edit / PDF" : b.groupLink,
                        "Send Group Link",
                        () -> {
                            if (members.isEmpty()) {
                                openWa("", repo.buildGroupLinkMessage(b, null, currentIssuerName()));
                            } else {
                                showBatchWaChooser("Send " + b.name + " Link", members, s -> repo.buildGroupLinkMessage(b, s, currentIssuerName()));
                            }
                        },
                        "Edit / PDF",
                        () -> DialogUi.styledBuilder(this)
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
            if (repo.batches.isEmpty()) addNote("No tuition batches yet. Tap + Batch Link above to create one.");
        } else if ("receipts".equals(activeTab)) {
            addInlineActionRow("Edit Institute Header (Optional)", this::showInstituteDialog);
            for (TuitionRepository.Receipt r : repo.receipts) {
                String issuerLine = (r.issuedByName != null && !r.issuedByName.isEmpty())
                        ? ("\nIssued by: " + r.issuedByName
                        + (r.issuedByAddress != null && !r.issuedByAddress.isEmpty() ? " · " + r.issuedByAddress : "")
                        + (r.issuedBySignature != null && !r.issuedBySignature.isEmpty() ? " · Signed" : ""))
                        : "";
                addCard(
                        r.receiptNo + " · " + r.studentName,
                        ("admission".equals(r.type) ? "ADMISSION" : "FEE") + " · " + r.batchName + " · " + r.dateStr,
                        "Paid: " + CrmRepository.formatINR(r.amountPaid) + " (" + r.paymentMode + ") · Balance: " + CrmRepository.formatINR(r.balanceDue) + issuerLine,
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
            if (repo.receipts.isEmpty()) {
                addNote("No receipts generated yet. Receipts automatically include your account name, address, and signature.");
            }
        }
    }

    private void addInlineActionRow(String label, Runnable action) {
        com.google.android.material.button.MaterialButton b = new com.google.android.material.button.MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14f);
        b.setMinHeight(DialogUi.dp(this, 44));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, DialogUi.dp(this, 10));
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        listContainer.addView(b);
    }

    private void addNote(String msg) {
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextSize(14.5f);
        tv.setLineSpacing(4f, 1.0f);
        tv.setPadding(DialogUi.dp(this, 12), DialogUi.dp(this, 20), DialogUi.dp(this, 12), DialogUi.dp(this, 20));
        tv.setTextColor(getColor(R.color.muted));
        listContainer.addView(tv);
    }

    private void confirmDelete(String title, Runnable onConfirm) {
        DialogUi.styledBuilder(this)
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
        card.findViewById(R.id.tvAccRoleBadge).setVisibility(View.GONE);
        card.findViewById(R.id.btnAccPromote).setVisibility(View.GONE);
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
        DialogUi.styledBuilder(this)
                .setTitle("Export Students Roster PDF")
                .setItems(opts, (d, which) -> exportRosterPdf(which == 0 ? "all" : repo.batches.get(which - 1).id))
                .show();
    }

    private void showBatchWaChooser(String title, List<TuitionRepository.Student> list, MsgBuilder builder) {
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            labels[i] = list.get(i).studentName + " (" + list.get(i).parentPhone + ")";
        }
        DialogUi.styledBuilder(this)
                .setTitle(title + " · Tap to open WA")
                .setItems(labels, (d, which) -> {
                    TuitionRepository.Student s = list.get(which);
                    openWa(s.parentPhone, builder.build(s));
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showClassFeeDialog(TuitionRepository.ClassFee existing) {
        TuitionRepository repo = PulseWaApp.tuition();
        LinearLayout box = DialogUi.makeContainer(this);
        EditText etClass = DialogUi.makeInput(this, "e.g., Class 10");
        EditText etSubj = DialogUi.makeInput(this, "e.g., Mathematics");
        EditText etMoFee = DialogUi.makeInput(this, "Monthly fee (₹)", InputType.TYPE_CLASS_NUMBER);
        EditText etAdmFee = DialogUi.makeInput(this, "Admission fee (₹, optional)", InputType.TYPE_CLASS_NUMBER);
        EditText etNotes = DialogUi.makeInput(this, "Notes (optional)");
        if (existing != null) {
            etClass.setText(existing.className);
            etSubj.setText(existing.subject);
            etMoFee.setText(String.valueOf(existing.monthlyFee));
            etAdmFee.setText(String.valueOf(existing.admissionFee));
            etNotes.setText(existing.notes == null ? "" : existing.notes);
        } else {
            etAdmFee.setText("0");
        }
        box.addView(DialogUi.makeLabel(this, "Class Name"));
        box.addView(etClass);
        box.addView(DialogUi.makeLabel(this, "Subject"));
        box.addView(etSubj);
        box.addView(DialogUi.makeLabel(this, "Monthly Tuition Fee (₹)"));
        box.addView(etMoFee);
        box.addView(DialogUi.makeLabel(this, "Admission Fee (₹)"));
        box.addView(etAdmFee);
        box.addView(DialogUi.makeLabel(this, "Notes"));
        box.addView(etNotes);

        DialogUi.styledBuilder(this)
                .setTitle(existing == null ? "Add Class Fee & Subject" : "Edit Class Fee")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String cls = etClass.getText().toString().trim();
                    String subj = etSubj.getText().toString().trim();
                    if (cls.isEmpty() || subj.isEmpty()) {
                        Toast.makeText(this, "Enter both class name and subject", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    repo.addOrUpdateClassFee(
                            existing == null ? null : existing.id,
                            cls, subj,
                            parseLong(etMoFee.getText().toString(), 0),
                            parseLong(etAdmFee.getText().toString(), 0),
                            etNotes.getText().toString(),
                            currentIssuerName()
                    );
                    setTab("classfees");
                    Toast.makeText(this, "Class fee plan saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAdmitDialog() {
        TuitionRepository repo = PulseWaApp.tuition();
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_admit_student, null);
        EditText etStu = view.findViewById(R.id.etAdmitStudent);
        EditText etParent = view.findViewById(R.id.etAdmitParent);
        EditText etPhone = view.findViewById(R.id.etAdmitPhone);
        Spinner spClassFee = view.findViewById(R.id.spAdmitClassFee);
        Spinner spBatch = view.findViewById(R.id.spAdmitBatch);
        EditText etClassName = view.findViewById(R.id.etAdmitClassName);
        EditText etSubject = view.findViewById(R.id.etAdmitSubject);
        EditText etAdmFee = view.findViewById(R.id.etAdmitAdmFee);
        EditText etMoFee = view.findViewById(R.id.etAdmitMoFee);
        EditText etPaid = view.findViewById(R.id.etAdmitPaid);
        Spinner spMode = view.findViewById(R.id.spAdmitMode);

        String[] cfLabels = new String[repo.classFees.size() + 1];
        cfLabels[0] = "Custom / Manual entry";
        for (int i = 0; i < repo.classFees.size(); i++) {
            TuitionRepository.ClassFee cf = repo.classFees.get(i);
            cfLabels[i + 1] = cf.className + " — " + cf.subject + " (" + CrmRepository.formatINR(cf.monthlyFee) + "/mo)";
        }
        spClassFee.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, cfLabels));

        String[] bNames = new String[repo.batches.size() + 1];
        bNames[0] = "No batch assigned";
        for (int i = 0; i < repo.batches.size(); i++) bNames[i + 1] = repo.batches.get(i).name;
        spBatch.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, bNames));
        spMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"UPI", "Cash", "Bank Transfer"}));

        spClassFee.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                if (pos > 0) {
                    TuitionRepository.ClassFee cf = repo.classFees.get(pos - 1);
                    etClassName.setText(cf.className);
                    etSubject.setText(cf.subject);
                    etAdmFee.setText(String.valueOf(cf.admissionFee));
                    etMoFee.setText(String.valueOf(cf.monthlyFee));
                    etPaid.setText(String.valueOf(cf.admissionFee + cf.monthlyFee));
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        spBatch.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                if (pos > 0 && spClassFee.getSelectedItemPosition() == 0) {
                    TuitionRepository.Batch sel = repo.batches.get(pos - 1);
                    if (etClassName.getText().toString().trim().isEmpty()) etClassName.setText(sel.name);
                    if (etSubject.getText().toString().trim().isEmpty()) etSubject.setText(sel.subject);
                    long adm = parseLong(etAdmFee.getText().toString(), 0);
                    etMoFee.setText(String.valueOf(sel.monthlyFee));
                    etPaid.setText(String.valueOf(adm + sel.monthlyFee));
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        DialogUi.styledBuilder(this)
                .setTitle("New Student Admission")
                .setView(view)
                .setPositiveButton("Admit & Receipt", (d, w) -> {
                    String sName = etStu.getText().toString().trim();
                    String pPhone = etPhone.getText().toString().trim();
                    if (sName.isEmpty() || pPhone.replaceAll("\\D", "").length() < 8) {
                        Toast.makeText(this, "Enter valid student name & parent WhatsApp number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int bPos = spBatch.getSelectedItemPosition();
                    TuitionRepository.Batch b = bPos > 0 ? repo.batches.get(bPos - 1) : null;
                    long admFee = parseLong(etAdmFee.getText().toString(), 0);
                    long moFee = parseLong(etMoFee.getText().toString(), b != null ? b.monthlyFee : 0);
                    long paid = parseLong(etPaid.getText().toString(), admFee + moFee);
                    AuthManager.Account issuer = PulseWaApp.auth().getCurrentUser();
                    TuitionRepository.Receipt r = repo.admitStudent(
                            sName,
                            etParent.getText().toString(),
                            pPhone,
                            b == null ? "" : b.id,
                            etClassName.getText().toString(),
                            etSubject.getText().toString(),
                            admFee, moFee, paid,
                            spMode.getSelectedItem().toString(),
                            "",
                            issuer
                    );
                    render();
                    showReceiptSuccess(r, b);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPayDialog(TuitionRepository.Student s) {
        LinearLayout box = DialogUi.makeContainer(this);
        EditText etAmt = DialogUi.makeInput(this, "Amount received (₹)", InputType.TYPE_CLASS_NUMBER);
        etAmt.setText(String.valueOf(s.feesDue > 0 ? s.feesDue : s.monthlyFee));
        Spinner spMode = new Spinner(this);
        spMode.setMinimumHeight(DialogUi.dp(this, 48));
        spMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"UPI", "Cash", "Bank Transfer"}));

        box.addView(DialogUi.makeLabel(this, "Amount Received (₹)"));
        box.addView(etAmt);
        box.addView(DialogUi.makeLabel(this, "Payment Mode"));
        box.addView(spMode);

        DialogUi.styledBuilder(this)
                .setTitle("Record Fee · " + s.studentName)
                .setView(box)
                .setPositiveButton("Save & Receipt", (d, w) -> {
                    long amt = parseLong(etAmt.getText().toString(), s.feesDue);
                    if (amt <= 0) return;
                    AuthManager.Account issuer = PulseWaApp.auth().getCurrentUser();
                    TuitionRepository.Receipt r = PulseWaApp.tuition().recordPayment(
                            s, amt, spMode.getSelectedItem().toString(), issuer);
                    render();
                    showReceiptSuccess(r, PulseWaApp.tuition().findBatch(s.batchId));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddExamDialog() {
        TuitionRepository repo = PulseWaApp.tuition();
        LinearLayout box = DialogUi.makeContainer(this);
        EditText etTitle = DialogUi.makeInput(this, "Exam title (e.g., Unit Test 1)");
        EditText etSubj = DialogUi.makeInput(this, "Subject");
        EditText etDate = DialogUi.makeInput(this, "Date (YYYY-MM-DD)");
        EditText etTime = DialogUi.makeInput(this, "Time (e.g., 5:00 PM - 6:30 PM)");
        EditText etSyl = DialogUi.makeInput(this, "Syllabus / Chapters");
        Spinner spBatch = new Spinner(this);
        spBatch.setMinimumHeight(DialogUi.dp(this, 48));
        String[] bNames = new String[repo.batches.size() + 1];
        bNames[0] = "All Batches";
        for (int i = 0; i < repo.batches.size(); i++) bNames[i + 1] = repo.batches.get(i).name;
        spBatch.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, bNames));

        box.addView(DialogUi.makeLabel(this, "Exam Title")); box.addView(etTitle);
        box.addView(DialogUi.makeLabel(this, "Batch")); box.addView(spBatch);
        box.addView(DialogUi.makeLabel(this, "Subject")); box.addView(etSubj);
        box.addView(DialogUi.makeLabel(this, "Date")); box.addView(etDate);
        box.addView(DialogUi.makeLabel(this, "Time")); box.addView(etTime);
        box.addView(DialogUi.makeLabel(this, "Syllabus")); box.addView(etSyl);

        DialogUi.styledBuilder(this)
                .setTitle("Schedule Exam Alert")
                .setView(box)
                .setPositiveButton("Save Exam", (d, w) -> {
                    if (etTitle.getText().toString().trim().isEmpty()) return;
                    int pos = spBatch.getSelectedItemPosition();
                    String bid = pos == 0 ? "all" : repo.batches.get(pos - 1).id;
                    repo.addExam(etTitle.getText().toString(), bid, etSubj.getText().toString(),
                            etDate.getText().toString(), etTime.getText().toString(), etSyl.getText().toString(), 40);
                    setTab("exams");
                    Toast.makeText(this, "Exam added", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showBatchDialog(TuitionRepository.Batch existing) {
        TuitionRepository repo = PulseWaApp.tuition();
        LinearLayout box = DialogUi.makeContainer(this);
        EditText etName = DialogUi.makeInput(this, "Batch name (e.g., Class 10 Maths)");
        EditText etSubj = DialogUi.makeInput(this, "Subject");
        EditText etSched = DialogUi.makeInput(this, "Schedule (e.g., Mon/Wed · 4 PM)");
        EditText etFee = DialogUi.makeInput(this, "Monthly Fee (₹)", InputType.TYPE_CLASS_NUMBER);
        EditText etLink = DialogUi.makeInput(this, "https://chat.whatsapp.com/...", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (existing != null) {
            etName.setText(existing.name);
            etSubj.setText(existing.subject);
            etSched.setText(existing.schedule);
            etFee.setText(String.valueOf(existing.monthlyFee));
            etLink.setText(existing.groupLink);
        }
        box.addView(DialogUi.makeLabel(this, "Batch Name")); box.addView(etName);
        box.addView(DialogUi.makeLabel(this, "Subject")); box.addView(etSubj);
        box.addView(DialogUi.makeLabel(this, "Schedule")); box.addView(etSched);
        box.addView(DialogUi.makeLabel(this, "Monthly Fee (₹)")); box.addView(etFee);
        box.addView(DialogUi.makeLabel(this, "WhatsApp Group Link")); box.addView(etLink);

        DialogUi.styledBuilder(this)
                .setTitle(existing == null ? "Add Batch & Group Link" : "Edit " + existing.name)
                .setView(box)
                .setPositiveButton("Save Batch", (d, w) -> {
                    if (etName.getText().toString().trim().isEmpty()) return;
                    repo.addOrUpdateBatch(existing == null ? null : existing.id, etName.getText().toString(),
                            etSubj.getText().toString(), etSched.getText().toString(),
                            parseLong(etFee.getText().toString(), 0), etLink.getText().toString());
                    setTab("batches");
                    Toast.makeText(this, "Batch saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showInstituteDialog() {
        TuitionRepository repo = PulseWaApp.tuition();
        LinearLayout box = DialogUi.makeContainer(this);
        EditText etName = DialogUi.makeInput(this, "Optional institute name"); etName.setText(repo.institute.name);
        EditText etTeacher = DialogUi.makeInput(this, "Defaults to account name"); etTeacher.setText(repo.institute.teacherName);
        EditText etPhone = DialogUi.makeInput(this, "Contact phone", InputType.TYPE_CLASS_PHONE); etPhone.setText(repo.institute.phone);
        EditText etAddr = DialogUi.makeInput(this, "Defaults to account address"); etAddr.setText(repo.institute.address);
        EditText etUpi = DialogUi.makeInput(this, "name@upi"); etUpi.setText(repo.institute.upiId);
        box.addView(DialogUi.makeLabel(this, "Institute Name (optional)")); box.addView(etName);
        box.addView(DialogUi.makeLabel(this, "Teacher Name (optional)")); box.addView(etTeacher);
        box.addView(DialogUi.makeLabel(this, "Phone")); box.addView(etPhone);
        box.addView(DialogUi.makeLabel(this, "Address (optional)")); box.addView(etAddr);
        box.addView(DialogUi.makeLabel(this, "UPI ID")); box.addView(etUpi);

        DialogUi.styledBuilder(this)
                .setTitle("Institute Header (Optional)")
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
        DialogUi.styledBuilder(this)
                .setTitle("Receipt " + r.receiptNo)
                .setMessage(PulseWaApp.tuition().buildAdmissionMessage(r, b))
                .setPositiveButton("Share PDF", (d, w) -> shareReceiptPdf(r))
                .setNeutralButton("Send WA", (d, w) -> openWa(r.parentPhone, PulseWaApp.tuition().buildAdmissionMessage(r, b)))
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

    private long parseLong(String s, long fallback) {
        try {
            long val = Long.parseLong(s.trim());
            return Math.max(0, val);
        } catch (Exception e) {
            return fallback;
        }
    }
}
