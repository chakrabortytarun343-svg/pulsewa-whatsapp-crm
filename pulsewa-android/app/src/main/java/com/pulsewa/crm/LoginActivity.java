package com.pulsewa.crm;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.pulsewa.crm.data.AuthManager;

public class LoginActivity extends AppCompatActivity {
    private boolean devMode = false;
    private Button tabUser, tabDev;
    private LinearLayout devBanner;
    private EditText etUsername, etPassword;
    private TextView tvError, tvHint, tvSubtitle;
    private MaterialButton btnSubmit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (PulseWaApp.auth().getCurrentUser() != null) {
            goMain();
            return;
        }

        getWindow().setFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.activity_login);
        com.pulsewa.crm.ui.EdgeToEdgeUtil.applySystemBarPadding(this);

        tabUser = findViewById(R.id.btnTabUser);
        tabDev = findViewById(R.id.btnTabDev);
        devBanner = findViewById(R.id.layoutDevBanner);
        etUsername = findViewById(R.id.etLoginUser);
        etPassword = findViewById(R.id.etLoginPass);
        tvError = findViewById(R.id.tvLoginError);
        tvHint = findViewById(R.id.tvLoginHint);
        tvSubtitle = findViewById(R.id.tvLoginSubtitle);
        btnSubmit = findViewById(R.id.btnLoginSubmit);

        tabUser.setOnClickListener(v -> setPortal(false));
        tabDev.setOnClickListener(v -> setPortal(true));
        btnSubmit.setOnClickListener(v -> doLogin());

        setPortal(false);
    }

    private void setPortal(boolean isDev) {
        this.devMode = isDev;
        tvError.setVisibility(View.GONE);
        devBanner.setVisibility(isDev ? View.VISIBLE : View.GONE);

        if (isDev) {
            tabDev.setBackgroundColor(getColor(R.color.amber_soft));
            tabDev.setTextColor(getColor(R.color.amber));
            tabUser.setBackgroundColor(0x00000000);
            tabUser.setTextColor(getColor(R.color.muted));
            tvSubtitle.setText("Developer Portal — accounts, roles & teams");
            btnSubmit.setText("Sign In as Developer");
            btnSubmit.setBackgroundColor(getColor(R.color.dev_bg));
            tvHint.setVisibility(View.GONE);
            etUsername.setHint("Enter username");
        } else {
            tabUser.setBackgroundColor(getColor(R.color.surface));
            tabUser.setTextColor(getColor(R.color.accent));
            tabDev.setBackgroundColor(0x00000000);
            tabDev.setTextColor(getColor(R.color.muted));
            tvSubtitle.setText("Tuition & WhatsApp workspace");
            btnSubmit.setText("Sign In to Workspace");
            btnSubmit.setBackgroundColor(getColor(R.color.accent));
            tvHint.setVisibility(View.GONE);
            etUsername.setHint("Enter username");
        }
    }

    private void doLogin() {
        String user = etUsername.getText().toString().trim();
        String pass = etPassword.getText().toString();
        tvError.setVisibility(View.GONE);
        try {
            AuthManager.Account acc = PulseWaApp.auth().login(user, pass, devMode);
            // Best-effort token sync with PulseWA Node.js server for Live WA mode
            String serverUrl = PulseWaApp.repo().getServerUrl();
            boolean isDevPortal = devMode;
            new Thread(() -> {
                try {
                    String tok = com.pulsewa.crm.data.ApiClient.serverLogin(serverUrl, user, pass, isDevPortal);
                    if (tok != null && !tok.isEmpty()) {
                        PulseWaApp.auth().setSession(acc, tok);
                    }
                } catch (Exception ignored) {
                    // Offline mode continues cleanly
                }
            }).start();
            Toast.makeText(this, devMode ? "Developer signed in" : "Welcome, " + acc.displayName, Toast.LENGTH_SHORT).show();
            goMain();
        } catch (Exception e) {
            tvError.setText(e.getMessage());
            tvError.setVisibility(View.VISIBLE);
        }
    }

    private void goMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
