package com.pulsewa.crm;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.pulsewa.crm.data.AuthManager;
import com.pulsewa.crm.data.Models;
import com.pulsewa.crm.ui.ConnectFragment;
import com.pulsewa.crm.ui.DashboardFragment;
import com.pulsewa.crm.ui.InboxFragment;
import com.pulsewa.crm.ui.ShareFragment;

public class MainActivity extends AppCompatActivity {
    private TextView tvHeaderTitle;
    private TextView tvModePill;
    private Button btnOpenDev;
    private FloatingActionButton fabNewContact;
    private int currentTabId = R.id.nav_dashboard;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (PulseWaApp.auth().getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);
        com.pulsewa.crm.ui.EdgeToEdgeUtil.applySystemBarPadding(this);

        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvModePill = findViewById(R.id.tvModePill);
        btnOpenDev = findViewById(R.id.btnOpenDev);
        fabNewContact = findViewById(R.id.fabNewContact);
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);

        btnOpenDev.setOnClickListener(v -> startActivity(new Intent(this, DevConsoleActivity.class)));
        findViewById(R.id.btnOpenTuition).setOnClickListener(v -> startActivity(new Intent(this, TuitionActivity.class)));
        findViewById(R.id.btnSignOut).setOnClickListener(v -> {
            PulseWaApp.auth().logout();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        bottomNav.setOnItemSelectedListener(item -> {
            currentTabId = item.getItemId();
            showTab(currentTabId);
            return true;
        });

        fabNewContact.setOnClickListener(v -> showNewContactDialog());
        updateModeBadge();
        showTab(R.id.nav_dashboard);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (PulseWaApp.auth().getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        updateModeBadge();
    }

    public void updateModeBadge() {
        AuthManager.Account u = PulseWaApp.auth().getCurrentUser();
        boolean isDev = u != null && "dev".equals(u.role);
        boolean isAdmin = u != null && "admin".equals(u.role);
        if (btnOpenDev != null) {
            btnOpenDev.setVisibility((isDev || isAdmin) ? View.VISIBLE : View.GONE);
            btnOpenDev.setText(isDev ? "Dev" : "Team");
        }
        boolean live = PulseWaApp.repo().isLiveMode();
        tvModePill.setText(live ? "Live WA" : "Demo");
        tvModePill.setBackgroundResource(live ? R.drawable.bg_pill_live : R.drawable.bg_pill_demo);
        tvModePill.setTextColor(getColor(live ? R.color.accent : R.color.amber));
    }

    private void showTab(int id) {
        Fragment f;
        if (id == R.id.nav_inbox) {
            tvHeaderTitle.setText("Inbox");
            fabNewContact.setVisibility(View.VISIBLE);
            f = new InboxFragment();
        } else if (id == R.id.nav_share) {
            tvHeaderTitle.setText("Share & Templates");
            fabNewContact.setVisibility(View.GONE);
            f = new ShareFragment();
        } else if (id == R.id.nav_connect) {
            tvHeaderTitle.setText("WhatsApp Web QR");
            fabNewContact.setVisibility(View.GONE);
            f = new ConnectFragment();
        } else {
            tvHeaderTitle.setText("PulseWA Dashboard");
            fabNewContact.setVisibility(View.VISIBLE);
            f = new DashboardFragment();
        }
        getSupportFragmentManager().beginTransaction().replace(R.id.fragmentContainer, f).commit();
    }

    public void switchToTab(int navId) {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        if (bottomNav != null) bottomNav.setSelectedItemId(navId);
        else showTab(navId);
    }

    public void refreshCurrentTab() {
        updateModeBadge();
        showTab(currentTabId);
    }

    private void showNewContactDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_new_contact, null);
        EditText etName = view.findViewById(R.id.etContactName);
        EditText etPhone = view.findViewById(R.id.etContactPhone);
        EditText etCompany = view.findViewById(R.id.etContactCompany);
        EditText etValue = view.findViewById(R.id.etContactValue);
        Spinner spStage = view.findViewById(R.id.spContactStage);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Models.STAGE_LABELS);
        spStage.setAdapter(adapter);

        new AlertDialog.Builder(this)
                .setTitle("New WhatsApp Contact")
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (name.isEmpty() || phone.replaceAll("\\D", "").length() < 8) {
                        Toast.makeText(this, "Enter valid name and phone number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long value = 0;
                    try {
                        value = Long.parseLong(etValue.getText().toString().trim());
                    } catch (NumberFormatException ignored) {}
                    String stage = Models.STAGE_KEYS[spStage.getSelectedItemPosition()];
                    PulseWaApp.repo().addDemoContact(name, phone, etCompany.getText().toString().trim(), stage, value);
                    Toast.makeText(this, "Contact added", Toast.LENGTH_SHORT).show();
                    refreshCurrentTab();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
