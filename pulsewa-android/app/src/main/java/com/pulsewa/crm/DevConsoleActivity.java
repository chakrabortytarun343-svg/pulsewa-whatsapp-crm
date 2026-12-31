package com.pulsewa.crm;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.pulsewa.crm.data.AuthManager;
import com.pulsewa.crm.ui.EdgeToEdgeUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DevConsoleActivity extends AppCompatActivity {
    private static final String TAB_ACCOUNTS = "accounts";
    private static final String TAB_TEAMS = "teams";
    private static final String TAB_AUDIT = "audit";

    private LinearLayout listContainer;
    private TextView tvTitle, tvSummary;
    private Button btnAddAction;
    private Button btnTabAccounts, btnTabTeams, btnTabAudit;
    private View roleFilterBar, collabToggleCard;
    private MaterialSwitch swGlobalCollab;

    private String currentTab = TAB_ACCOUNTS;
    private String roleFilter = "all";
    private boolean isDev = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!PulseWaApp.auth().isCurrentAdminOrDev()) {
            Toast.makeText(this, "Admin or Developer account required", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        isDev = PulseWaApp.auth().isCurrentDev();
        currentTab = isDev ? TAB_ACCOUNTS : TAB_TEAMS;

        getWindow().setFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.activity_dev_console);
        EdgeToEdgeUtil.applySystemBarPadding(this);

        tvTitle = findViewById(R.id.tvDevTitle);
        tvSummary = findViewById(R.id.tvDevSummary);
        btnAddAction = findViewById(R.id.btnDevAddAccount);
        listContainer = findViewById(R.id.devAccountsList);
        btnTabAccounts = findViewById(R.id.btnTabDevAccounts);
        btnTabTeams = findViewById(R.id.btnTabDevTeams);
        btnTabAudit = findViewById(R.id.btnTabDevAudit);
        roleFilterBar = findViewById(R.id.devRoleFilterBar);
        collabToggleCard = findViewById(R.id.devCollabToggleCard);
        swGlobalCollab = findViewById(R.id.swGlobalTeamCollab);

        tvTitle.setText(isDev ? "Developer Console" : "Team Workspace");

        findViewById(R.id.btnDevBack).setOnClickListener(v -> finish());
        btnAddAction.setOnClickListener(v -> {
            if (TAB_TEAMS.equals(currentTab)) openTeamDialog(null);
            else if (isDev) openAccountDialog(null);
        });

        btnTabAccounts.setVisibility(isDev ? View.VISIBLE : View.GONE);
        btnTabAudit.setVisibility(isDev ? View.VISIBLE : View.GONE);

        btnTabAccounts.setOnClickListener(v -> { currentTab = TAB_ACCOUNTS; render(); });
        btnTabTeams.setOnClickListener(v -> { currentTab = TAB_TEAMS; render(); });
        btnTabAudit.setOnClickListener(v -> { currentTab = TAB_AUDIT; render(); });

        findViewById(R.id.chipFilterAll).setOnClickListener(v -> { roleFilter = "all"; render(); });
        findViewById(R.id.chipFilterAdmin).setOnClickListener(v -> { roleFilter = "admin"; render(); });
        findViewById(R.id.chipFilterUser).setOnClickListener(v -> { roleFilter = "user"; render(); });
        findViewById(R.id.chipFilterDev).setOnClickListener(v -> { roleFilter = "dev"; render(); });

        swGlobalCollab.setChecked(PulseWaApp.auth().isTeamCollabEnabled());
        swGlobalCollab.setEnabled(isDev);
        swGlobalCollab.setOnCheckedChangeListener((btn, checked) -> {
            if (!btn.isPressed() || !isDev) return;
            PulseWaApp.auth().setTeamCollabEnabled(checked);
            Toast.makeText(this, "Admin Team Mode " + (checked ? "enabled" : "paused"), Toast.LENGTH_SHORT).show();
            render();
        });

        render();
    }

    private void updateTabColors() {
        btnTabAccounts.setTextColor(getColor(TAB_ACCOUNTS.equals(currentTab) ? R.color.accent : R.color.muted));
        btnTabTeams.setTextColor(getColor(TAB_TEAMS.equals(currentTab) ? R.color.accent : R.color.muted));
        btnTabAudit.setTextColor(getColor(TAB_AUDIT.equals(currentTab) ? R.color.accent : R.color.muted));

        int[] chipIds = {R.id.chipFilterAll, R.id.chipFilterAdmin, R.id.chipFilterUser, R.id.chipFilterDev};
        String[] keys = {"all", "admin", "user", "dev"};
        for (int i = 0; i < chipIds.length; i++) {
            Button b = findViewById(chipIds[i]);
            boolean active = keys[i].equals(roleFilter);
            b.setTextColor(getColor(active ? R.color.accent : R.color.ink_2));
        }
    }

    private void render() {
        updateTabColors();
        List<AuthManager.Account> accounts = PulseWaApp.auth().listAccounts();
        List<AuthManager.Team> teams = PulseWaApp.auth().listTeams();
        int admins = 0, devs = 0;
        for (AuthManager.Account a : accounts) {
            if ("admin".equals(a.role)) admins++;
            if ("dev".equals(a.role)) devs++;
        }
        tvSummary.setText(accounts.size() + " accounts · " + admins + " admins · " + teams.size() + " teams");

        roleFilterBar.setVisibility(TAB_ACCOUNTS.equals(currentTab) && isDev ? View.VISIBLE : View.GONE);
        collabToggleCard.setVisibility(TAB_TEAMS.equals(currentTab) ? View.VISIBLE : View.GONE);
        swGlobalCollab.setChecked(PulseWaApp.auth().isTeamCollabEnabled());

        if (TAB_ACCOUNTS.equals(currentTab) && isDev) {
            btnAddAction.setVisibility(View.VISIBLE);
            btnAddAction.setText("+ Account");
            renderAccounts(accounts);
        } else if (TAB_TEAMS.equals(currentTab)) {
            btnAddAction.setVisibility(View.VISIBLE);
            btnAddAction.setText("+ Team");
            renderTeams(teams, accounts);
        } else {
            btnAddAction.setVisibility(View.GONE);
            renderAudit();
        }
    }

    private void renderAccounts(List<AuthManager.Account> list) {
        AuthManager.Account me = PulseWaApp.auth().getCurrentUser();
        listContainer.removeAllViews();
        int shown = 0;

        for (AuthManager.Account a : list) {
            if (!"all".equals(roleFilter) && !roleFilter.equals(a.role)) continue;
            shown++;

            View row = LayoutInflater.from(this).inflate(R.layout.item_account, listContainer, false);
            TextView tvName = row.findViewById(R.id.tvAccName);
            TextView tvBadge = row.findViewById(R.id.tvAccRoleBadge);
            TextView tvMeta = row.findViewById(R.id.tvAccMeta);
            TextView tvPerms = row.findViewById(R.id.tvAccPerms);
            MaterialSwitch sw = row.findViewById(R.id.swAccActive);
            Button btnPromote = row.findViewById(R.id.btnAccPromote);

            boolean isSelf = me != null && me.id.equals(a.id);
            boolean isDevAcc = "dev".equals(a.role);
            boolean isAdminAcc = "admin".equals(a.role);

            tvName.setText(a.displayName + " (@" + a.username + ")");
            tvBadge.setText(a.role.toUpperCase(Locale.ROOT));
            if (isDevAcc) {
                tvBadge.setBackgroundColor(getColor(R.color.dev_bg));
                tvBadge.setTextColor(getColor(R.color.dev_ink));
            } else if (isAdminAcc) {
                tvBadge.setBackgroundColor(getColor(R.color.admin_soft));
                tvBadge.setTextColor(getColor(R.color.accent_dark));
            } else {
                tvBadge.setBackgroundColor(getColor(R.color.surface_alt));
                tvBadge.setTextColor(getColor(R.color.ink_2));
            }

            String teamName = PulseWaApp.auth().teamName(a.teamId);
            String meta = "Team: " + teamName + (a.active ? " · Active" : " · SUSPENDED")
                    + (a.address != null && !a.address.isEmpty() ? "\nAddress: " + a.address : "")
                    + (a.signatureBase64 != null && !a.signatureBase64.isEmpty() ? " · Signature saved" : "")
                    + (a.notes.isEmpty() ? "" : "\n" + a.notes);
            tvMeta.setText(meta);

            tvPerms.setText(isDevAcc ? "Full Developer Console, Role & Team control" :
                    isAdminAcc ? "Admin Co-Owner · Leads team & collaborates with other admins" :
                            "AutoReply:" + (a.canAutoReply ? "ON" : "OFF")
                                    + " · Share:" + (a.canBroadcast ? "ON" : "OFF")
                                    + " · Export:" + (a.canExport ? "ON" : "OFF")
                                    + " · WA QR:" + (a.canConnectWA ? "ON" : "OFF"));

            sw.setChecked(a.active);
            sw.setEnabled(!isSelf);
            sw.setOnCheckedChangeListener((btn, checked) -> {
                if (!btn.isPressed()) return;
                try {
                    PulseWaApp.auth().updateAccount(a.id, a.username, a.displayName, a.address, null, a.role, a.teamId, checked,
                            a.canAutoReply, a.canBroadcast, a.canExport, a.canConnectWA, a.notes);
                    PulseWaApp.auth().addAudit(me == null ? "dev" : me.username,
                            checked ? "account_activated" : "account_suspended", "@" + a.username);
                    render();
                } catch (Exception e) {
                    Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    render();
                }
            });

            if (isDevAcc) {
                btnPromote.setVisibility(View.GONE);
            } else {
                btnPromote.setVisibility(View.VISIBLE);
                btnPromote.setText(isAdminAcc ? "Remove Admin" : "Make Admin");
                btnPromote.setTextColor(getColor(isAdminAcc ? R.color.muted : R.color.accent));
                btnPromote.setOnClickListener(v -> {
                    String nextRole = isAdminAcc ? "user" : "admin";
                    try {
                        PulseWaApp.auth().setRole(a.id, nextRole);
                        Toast.makeText(this,
                                "admin".equals(nextRole) ? a.displayName + " promoted to Admin" : a.displayName + " set to Teacher/User",
                                Toast.LENGTH_SHORT).show();
                        render();
                    } catch (Exception e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }

            row.findViewById(R.id.btnAccEdit).setOnClickListener(v -> openAccountDialog(a));
            View btnDel = row.findViewById(R.id.btnAccDelete);
            btnDel.setVisibility(isSelf ? View.GONE : View.VISIBLE);
            btnDel.setOnClickListener(v -> com.pulsewa.crm.ui.DialogUi.styledBuilder(this)
                    .setTitle("Delete @" + a.username + "?")
                    .setPositiveButton("Delete", (d, w) -> {
                        try {
                            PulseWaApp.auth().deleteAccount(a.id);
                            render();
                            Toast.makeText(this, "Account deleted", Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show());

            listContainer.addView(row);
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("No accounts match this role filter.");
            empty.setTextColor(getColor(R.color.muted));
            empty.setTextSize(14f);
            empty.setPadding(8, 20, 8, 20);
            listContainer.addView(empty);
        }
    }

    private void renderTeams(List<AuthManager.Team> teams, List<AuthManager.Account> allAccounts) {
        listContainer.removeAllViews();
        for (AuthManager.Team t : teams) {
            View card = LayoutInflater.from(this).inflate(R.layout.item_team, listContainer, false);
            TextView tvName = card.findViewById(R.id.tvTeamName);
            TextView tvMeta = card.findViewById(R.id.tvTeamMeta);
            TextView tvDesc = card.findViewById(R.id.tvTeamDesc);
            TextView tvFlags = card.findViewById(R.id.tvTeamFlags);
            TextView tvMembers = card.findViewById(R.id.tvTeamMembers);
            LinearLayout notesBox = card.findViewById(R.id.teamNotesContainer);

            List<AuthManager.Account> members = PulseWaApp.auth().membersOfTeam(t.id);
            int adminCount = 0;
            StringBuilder mStr = new StringBuilder();
            for (AuthManager.Account m : members) {
                if ("admin".equals(m.role) || "dev".equals(m.role)) adminCount++;
                if (mStr.length() > 0) mStr.append("  ·  ");
                mStr.append(m.displayName).append(" (").append(m.role.toUpperCase(Locale.ROOT)).append(")");
            }

            tvName.setText(t.name);
            tvMeta.setText((t.branch.isEmpty() ? "Shared Workspace" : t.branch)
                    + " · " + members.size() + " members (" + adminCount + " admin/dev)");
            tvDesc.setText(t.description.isEmpty() ? "Co-admins work together in this team." : t.description);
            tvFlags.setText("Team Mode: " + (t.collabMode ? "ON" : "OFF")
                    + "  ·  Shared Inbox: " + (t.sharedInbox ? "ON" : "OFF")
                    + "  ·  Shared Students: " + (t.sharedStudents ? "ON" : "OFF"));
            tvMembers.setText(mStr.length() == 0 ? "No members assigned yet." : mStr.toString());

            card.findViewById(R.id.btnTeamEdit).setOnClickListener(v -> openTeamDialog(t));
            View btnDel = card.findViewById(R.id.btnTeamDelete);
            btnDel.setVisibility(isDev && teams.size() > 1 ? View.VISIBLE : View.GONE);
            btnDel.setOnClickListener(v -> com.pulsewa.crm.ui.DialogUi.styledBuilder(this)
                    .setTitle("Delete \"" + t.name + "\"?")
                    .setMessage("Members will be moved to another active team.")
                    .setPositiveButton("Delete", (d, w) -> {
                        try {
                            PulseWaApp.auth().deleteTeam(t.id);
                            render();
                        } catch (Exception e) {
                            Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show());

            card.findViewById(R.id.btnTeamAddMember).setOnClickListener(v -> openAssignMemberDialog(t, allAccounts));
            card.findViewById(R.id.btnTeamPostNote).setOnClickListener(v -> openPostNoteDialog(t));

            notesBox.removeAllViews();
            if (t.notes.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("No handoff notes yet. Tap + Post Note to coordinate with co-admins.");
                empty.setTextColor(getColor(R.color.muted));
                empty.setTextSize(13f);
                notesBox.addView(empty);
            } else {
                for (AuthManager.TeamNote n : t.notes) {
                    LinearLayout item = new LinearLayout(this);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setBackgroundColor(getColor(n.pinned ? R.color.accent_soft : R.color.surface_alt));
                    item.setPadding(24, 18, 24, 18);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.bottomMargin = 12;
                    item.setLayoutParams(lp);

                    TextView meta = new TextView(this);
                    meta.setText((n.pinned ? "[PINNED] " : "") + n.author + " (" + n.authorRole.toUpperCase(Locale.ROOT) + ") · " + n.createdAt);
                    meta.setTextSize(11.5f);
                    meta.setTextColor(getColor(R.color.muted));
                    meta.setTypeface(null, Typeface.BOLD);

                    TextView body = new TextView(this);
                    body.setText((n.resolved ? "[DONE] " : "") + n.text);
                    body.setTextSize(13.5f);
                    body.setTextColor(getColor(n.resolved ? R.color.muted : R.color.ink));
                    body.setPadding(0, 6, 0, 0);

                    item.addView(meta);
                    item.addView(body);
                    item.setOnClickListener(v -> {
                        String[] actions = {n.pinned ? "Unpin" : "Pin", n.resolved ? "Reopen" : "Mark Done", "Delete Note"};
                        com.pulsewa.crm.ui.DialogUi.styledBuilder(this)
                                .setTitle("Team Note")
                                .setItems(actions, (d, which) -> {
                                    if (which == 0) PulseWaApp.auth().toggleNotePin(t.id, n.id);
                                    else if (which == 1) PulseWaApp.auth().toggleNoteResolved(t.id, n.id);
                                    else PulseWaApp.auth().deleteTeamNote(t.id, n.id);
                                    render();
                                })
                                .show();
                    });
                    notesBox.addView(item);
                }
            }
            listContainer.addView(card);
        }
    }

    private void renderAudit() {
        listContainer.removeAllViews();
        List<AuthManager.AuditEntry> entries = PulseWaApp.auth().listAudit();
        if (entries.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No audit entries yet.");
            empty.setTextColor(getColor(R.color.muted));
            empty.setTextSize(14f);
            empty.setPadding(8, 20, 8, 20);
            listContainer.addView(empty);
            return;
        }
        for (AuthManager.AuditEntry e : entries) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setPadding(30, 22, 30, 22);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = 16;
            card.setLayoutParams(lp);

            TextView head = new TextView(this);
            head.setText("@" + e.actor + " · " + e.action + " · " + e.createdAt);
            head.setTextSize(12.5f);
            head.setTextColor(getColor(R.color.accent_dark));
            head.setTypeface(null, Typeface.BOLD);

            TextView body = new TextView(this);
            body.setText(e.detail);
            body.setTextSize(14f);
            body.setTextColor(getColor(R.color.ink));
            body.setPadding(0, 6, 0, 0);

            card.addView(head);
            card.addView(body);
            listContainer.addView(card);
        }
    }

    private void openAssignMemberDialog(AuthManager.Team team, List<AuthManager.Account> allAccounts) {
        List<AuthManager.Account> candidates = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (AuthManager.Account a : allAccounts) {
            if (!team.id.equals(a.teamId) && (isDev || !"dev".equals(a.role))) {
                candidates.add(a);
                labels.add(a.displayName + " (@" + a.username + " · " + a.role.toUpperCase(Locale.ROOT) + ")");
            }
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "All eligible accounts are already in this team", Toast.LENGTH_SHORT).show();
            return;
        }
        com.pulsewa.crm.ui.DialogUi.styledBuilder(this)
                .setTitle("Assign to " + team.name)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    try {
                        PulseWaApp.auth().assignTeam(candidates.get(which).id, team.id);
                        Toast.makeText(this, "Added to " + team.name, Toast.LENGTH_SHORT).show();
                        render();
                    } catch (Exception e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openPostNoteDialog(AuthManager.Team team) {
        LinearLayout box = com.pulsewa.crm.ui.DialogUi.makeContainer(this);
        EditText et = com.pulsewa.crm.ui.DialogUi.makeInput(this, "Write a handoff note for co-admins...");
        box.addView(et);
        com.pulsewa.crm.ui.DialogUi.styledBuilder(this)
                .setTitle("Post Note · " + team.name)
                .setView(box)
                .setPositiveButton("Post", (d, w) -> {
                    try {
                        PulseWaApp.auth().addTeamNote(team.id, et.getText().toString());
                        render();
                    } catch (Exception e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openTeamDialog(AuthManager.Team existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_team, null);
        EditText etName = view.findViewById(R.id.etTeamName);
        EditText etBranch = view.findViewById(R.id.etTeamBranch);
        EditText etDesc = view.findViewById(R.id.etTeamDesc);
        CheckBox cbCollab = view.findViewById(R.id.cbTeamCollab);
        CheckBox cbInbox = view.findViewById(R.id.cbTeamSharedInbox);
        CheckBox cbStudents = view.findViewById(R.id.cbTeamSharedStudents);

        if (existing != null) {
            etName.setText(existing.name);
            etBranch.setText(existing.branch);
            etDesc.setText(existing.description);
            cbCollab.setChecked(existing.collabMode);
            cbInbox.setChecked(existing.sharedInbox);
            cbStudents.setChecked(existing.sharedStudents);
        }

        com.pulsewa.crm.ui.DialogUi.styledBuilder(this)
                .setTitle(existing == null ? "Create Team" : "Edit " + existing.name)
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        PulseWaApp.auth().saveTeam(
                                existing == null ? null : existing.id,
                                etName.getText().toString(),
                                etBranch.getText().toString(),
                                etDesc.getText().toString(),
                                cbCollab.isChecked(),
                                cbInbox.isChecked(),
                                cbStudents.isChecked()
                        );
                        Toast.makeText(this, existing == null ? "Team created" : "Team updated", Toast.LENGTH_SHORT).show();
                        render();
                    } catch (Exception e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openAccountDialog(AuthManager.Account existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_account, null);
        EditText etUser = view.findViewById(R.id.etAccUsername);
        EditText etDisplay = view.findViewById(R.id.etAccDisplayName);
        EditText etAddress = view.findViewById(R.id.etAccAddress);
        EditText etPass = view.findViewById(R.id.etAccPassword);
        EditText etNotes = view.findViewById(R.id.etAccNotes);
        Spinner spRole = view.findViewById(R.id.spAccRole);
        Spinner spTeam = view.findViewById(R.id.spAccTeam);
        CheckBox cbAr = view.findViewById(R.id.cbPermAutoReply);
        CheckBox cbBr = view.findViewById(R.id.cbPermBroadcast);
        CheckBox cbEx = view.findViewById(R.id.cbPermExport);
        CheckBox cbWa = view.findViewById(R.id.cbPermWa);

        spRole.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Teacher / Staff (User)", "Admin (Co-Owner / Team Lead)", "Developer (Full Control)"}));

        List<AuthManager.Team> teams = PulseWaApp.auth().listTeams();
        List<String> teamLabels = new ArrayList<>();
        teamLabels.add("Unassigned");
        int selTeam = 0;
        for (int i = 0; i < teams.size(); i++) {
            teamLabels.add(teams.get(i).name);
            if (existing != null && teams.get(i).id.equals(existing.teamId)) selTeam = i + 1;
        }
        spTeam.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, teamLabels));
        spTeam.setSelection(selTeam);

        if (existing != null) {
            etUser.setText(existing.username);
            etUser.setEnabled(true);
            etDisplay.setText(existing.displayName);
            etAddress.setText(existing.address == null ? "" : existing.address);
            etPass.setHint("New password (leave blank to keep)");
            etNotes.setText(existing.notes);
            spRole.setSelection("dev".equals(existing.role) ? 2 : "admin".equals(existing.role) ? 1 : 0);
            cbAr.setChecked(existing.canAutoReply);
            cbBr.setChecked(existing.canBroadcast);
            cbEx.setChecked(existing.canExport);
            cbWa.setChecked(existing.canConnectWA);
        }

        com.pulsewa.crm.ui.DialogUi.styledBuilder(this)
                .setTitle(existing == null ? "Add Account" : "Edit @" + existing.username)
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    int rp = spRole.getSelectedItemPosition();
                    String role = rp == 2 ? "dev" : rp == 1 ? "admin" : "user";
                    int tp = spTeam.getSelectedItemPosition();
                    String teamId = tp <= 0 ? "" : teams.get(tp - 1).id;
                    try {
                        if (existing == null) {
                            PulseWaApp.auth().createAccount(
                                    etUser.getText().toString(),
                                    etDisplay.getText().toString(),
                                    etAddress.getText().toString(),
                                    etPass.getText().toString(),
                                    role,
                                    teamId,
                                    cbAr.isChecked(), cbBr.isChecked(), cbEx.isChecked(), cbWa.isChecked(),
                                    etNotes.getText().toString()
                            );
                            Toast.makeText(this, "Account created", Toast.LENGTH_SHORT).show();
                        } else {
                            String oldName = existing.username;
                            String newName = etUser.getText().toString().trim();
                            String newPw = etPass.getText().toString();
                            PulseWaApp.auth().updateAccount(
                                    existing.id,
                                    newName,
                                    etDisplay.getText().toString(),
                                    etAddress.getText().toString(),
                                    newPw,
                                    role,
                                    teamId,
                                    existing.active,
                                    cbAr.isChecked(), cbBr.isChecked(), cbEx.isChecked(), cbWa.isChecked(),
                                    etNotes.getText().toString()
                            );
                            AuthManager.Account me = PulseWaApp.auth().getCurrentUser();
                            String detail = "@" + oldName + (oldName.equalsIgnoreCase(existing.username) ? "" : " -> @" + existing.username)
                                    + (newPw.isEmpty() ? "" : " (password changed)")
                                    + " (role=" + role.toUpperCase(Locale.ROOT) + ")";
                            PulseWaApp.auth().addAudit(me == null ? "dev" : me.username, "account_updated", detail);
                            Toast.makeText(this, "Account updated", Toast.LENGTH_SHORT).show();
                        }
                        render();
                    } catch (Exception e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
