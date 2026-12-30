package com.pulsewa.crm;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.pulsewa.crm.data.AuthManager;

import java.util.List;

public class DevConsoleActivity extends AppCompatActivity {
    private LinearLayout accountsList;
    private TextView tvSummary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!PulseWaApp.auth().isCurrentDev()) {
            Toast.makeText(this, "Developer account required", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        setContentView(R.layout.activity_dev_console);
        com.pulsewa.crm.ui.EdgeToEdgeUtil.applySystemBarPadding(this);
        accountsList = findViewById(R.id.devAccountsList);
        tvSummary = findViewById(R.id.tvDevSummary);

        findViewById(R.id.btnDevBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnDevAddAccount).setOnClickListener(v -> openAccountDialog(null));
        render();
    }

    private void render() {
        List<AuthManager.Account> list = PulseWaApp.auth().listAccounts();
        AuthManager.Account me = PulseWaApp.auth().getCurrentUser();
        int active = 0, devs = 0;
        for (AuthManager.Account a : list) {
            if (a.active) active++;
            if ("dev".equals(a.role)) devs++;
        }
        tvSummary.setText(list.size() + " accounts · " + active + " active · " + devs + " dev");

        accountsList.removeAllViews();
        for (AuthManager.Account a : list) {
            View row = LayoutInflater.from(this).inflate(R.layout.item_account, accountsList, false);
            TextView tvName = row.findViewById(R.id.tvAccName);
            TextView tvMeta = row.findViewById(R.id.tvAccMeta);
            TextView tvPerms = row.findViewById(R.id.tvAccPerms);
            MaterialSwitch sw = row.findViewById(R.id.swAccActive);

            boolean isSelf = me != null && me.id.equals(a.id);
            boolean isDev = "dev".equals(a.role);
            tvName.setText(a.displayName + " (@" + a.username + ")");
            tvMeta.setText((isDev ? "DEVELOPER" : "NORMAL USER") + (a.active ? " · Active" : " · SUSPENDED")
                    + (a.notes.isEmpty() ? "" : " · " + a.notes));
            tvPerms.setText(isDev ? "Full console & account permissions" :
                    "AutoReply:" + (a.canAutoReply ? "ON" : "OFF")
                            + " · Share:" + (a.canBroadcast ? "ON" : "OFF")
                            + " · Export:" + (a.canExport ? "ON" : "OFF")
                            + " · WA QR:" + (a.canConnectWA ? "ON" : "OFF"));

            sw.setChecked(a.active);
            sw.setEnabled(!isSelf);
            sw.setOnCheckedChangeListener((btn, checked) -> {
                if (!btn.isPressed()) return;
                try {
                    PulseWaApp.auth().updateAccount(a.id, a.displayName, null, a.role, checked,
                            a.canAutoReply, a.canBroadcast, a.canExport, a.canConnectWA, a.notes);
                    render();
                } catch (Exception e) {
                    Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    render();
                }
            });

            row.findViewById(R.id.btnAccEdit).setOnClickListener(v -> openAccountDialog(a));
            View btnDel = row.findViewById(R.id.btnAccDelete);
            btnDel.setVisibility(isSelf ? View.GONE : View.VISIBLE);
            btnDel.setOnClickListener(v -> new AlertDialog.Builder(this)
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

            accountsList.addView(row);
        }
    }

    private void openAccountDialog(AuthManager.Account existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_account, null);
        EditText etUser = view.findViewById(R.id.etAccUsername);
        EditText etDisplay = view.findViewById(R.id.etAccDisplayName);
        EditText etPass = view.findViewById(R.id.etAccPassword);
        EditText etNotes = view.findViewById(R.id.etAccNotes);
        Spinner spRole = view.findViewById(R.id.spAccRole);
        CheckBox cbAr = view.findViewById(R.id.cbPermAutoReply);
        CheckBox cbBr = view.findViewById(R.id.cbPermBroadcast);
        CheckBox cbEx = view.findViewById(R.id.cbPermExport);
        CheckBox cbWa = view.findViewById(R.id.cbPermWa);

        ArrayAdapter<String> roleAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Normal Account (User)", "Developer Account"});
        spRole.setAdapter(roleAdapter);

        if (existing != null) {
            etUser.setText(existing.username);
            etUser.setEnabled(false);
            etDisplay.setText(existing.displayName);
            etPass.setHint("New password (leave blank to keep)");
            etNotes.setText(existing.notes);
            spRole.setSelection("dev".equals(existing.role) ? 1 : 0);
            cbAr.setChecked(existing.canAutoReply);
            cbBr.setChecked(existing.canBroadcast);
            cbEx.setChecked(existing.canExport);
            cbWa.setChecked(existing.canConnectWA);
        }

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Add Account" : "Edit @" + existing.username)
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    String role = spRole.getSelectedItemPosition() == 1 ? "dev" : "user";
                    try {
                        if (existing == null) {
                            PulseWaApp.auth().createAccount(
                                    etUser.getText().toString(),
                                    etDisplay.getText().toString(),
                                    etPass.getText().toString(),
                                    role,
                                    cbAr.isChecked(), cbBr.isChecked(), cbEx.isChecked(), cbWa.isChecked(),
                                    etNotes.getText().toString()
                            );
                            Toast.makeText(this, "Account created", Toast.LENGTH_SHORT).show();
                        } else {
                            PulseWaApp.auth().updateAccount(
                                    existing.id,
                                    etDisplay.getText().toString(),
                                    etPass.getText().toString(),
                                    role,
                                    existing.active,
                                    cbAr.isChecked(), cbBr.isChecked(), cbEx.isChecked(), cbWa.isChecked(),
                                    etNotes.getText().toString()
                            );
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
