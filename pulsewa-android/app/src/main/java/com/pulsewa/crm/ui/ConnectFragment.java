package com.pulsewa.crm.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.pulsewa.crm.MainActivity;
import com.pulsewa.crm.PulseWaApp;
import com.pulsewa.crm.R;
import com.pulsewa.crm.data.ApiClient;
import com.pulsewa.crm.data.Models;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ConnectFragment extends Fragment {
    private EditText etServerUrl;
    private MaterialSwitch swLiveMode;
    private ImageView ivQr;
    private TextView tvStatus, tvQrHint, tvError;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_connect, container, false);
        etServerUrl = v.findViewById(R.id.etServerUrl);
        swLiveMode = v.findViewById(R.id.swLiveMode);
        ivQr = v.findViewById(R.id.ivQrCode);
        tvStatus = v.findViewById(R.id.tvWaStatusBadge);
        tvQrHint = v.findViewById(R.id.tvQrHint);
        tvError = v.findViewById(R.id.tvWaError);

        etServerUrl.setText(PulseWaApp.repo().getServerUrl());
        swLiveMode.setChecked(PulseWaApp.repo().isLiveMode());
        swLiveMode.setOnCheckedChangeListener((btn, checked) -> {
            PulseWaApp.repo().setMode(checked ? "live" : "demo");
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).updateModeBadge();
            }
            Toast.makeText(getContext(), checked ? "Switched to Live WA mode" : "Switched to Demo mode", Toast.LENGTH_SHORT).show();
        });

        v.findViewById(R.id.btnSaveServer).setOnClickListener(x -> {
            saveUrl();
            runStatusAction("status");
        });
        com.pulsewa.crm.data.AuthManager.Account curUser = PulseWaApp.auth().getCurrentUser();
        boolean canWa = curUser == null || "dev".equals(curUser.role) || "admin".equals(curUser.role) || curUser.canConnectWA;
        View btnQr = v.findViewById(R.id.btnConnectQr);
        btnQr.setEnabled(canWa);
        btnQr.setAlpha(canWa ? 1f : 0.45f);
        btnQr.setOnClickListener(x -> {
            saveUrl();
            runStatusAction("connect");
        });
        v.findViewById(R.id.btnRefreshQr).setOnClickListener(x -> {
            saveUrl();
            runStatusAction("status");
        });
        v.findViewById(R.id.btnDisconnectWa).setOnClickListener(x -> {
            saveUrl();
            runStatusAction("disconnect");
        });
        v.findViewById(R.id.btnResetDemo).setOnClickListener(x -> {
            PulseWaApp.repo().resetDemoData();
            Toast.makeText(getContext(), "Demo dataset restored", Toast.LENGTH_SHORT).show();
        });

        return v;
    }

    private void saveUrl() {
        PulseWaApp.repo().setServerUrl(etServerUrl.getText().toString());
    }

    private void runStatusAction(String action) {
        String base = PulseWaApp.repo().getServerUrl();
        tvError.setVisibility(View.GONE);
        tvQrHint.setText("Contacting PulseWA server…");
        executor.execute(() -> {
            try {
                Models.WaStatus s;
                if ("connect".equals(action)) s = ApiClient.connectWa(base);
                else if ("disconnect".equals(action)) s = ApiClient.disconnectWa(base);
                else s = ApiClient.getWaStatus(base);
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> renderStatus(s));
                }
            } catch (Exception e) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> {
                        tvStatus.setText("Offline");
                        tvError.setVisibility(View.VISIBLE);
                        tvError.setText("Cannot reach " + base + " — start PulseWA server on your computer/LAN and enter its IP URL. (" + e.getMessage() + ")");
                        tvQrHint.setText("Use Demo mode offline anytime or connect to your PulseWA server for live WhatsApp Web QR sync.");
                        ivQr.setVisibility(View.GONE);
                    });
                }
            }
        });
    }

    private void renderStatus(Models.WaStatus s) {
        tvStatus.setText(s.state.toUpperCase());
        if (s.lastError != null && !s.lastError.isEmpty()) {
            tvError.setVisibility(View.VISIBLE);
            tvError.setText(s.lastError);
        } else {
            tvError.setVisibility(View.GONE);
        }

        if ("connected".equals(s.state)) {
            ivQr.setVisibility(View.GONE);
            tvQrHint.setText("Connected as " + (s.userName == null || s.userName.isEmpty() ? s.userPhone : s.userName)
                    + "\nSynced " + s.syncedChats + " chats · " + s.syncedMessages + " messages.\nToggle Live WA ON above to manage real chats!");
        } else if ("qr_ready".equals(s.state) && s.qrDataUrl != null && s.qrDataUrl.contains(",")) {
            try {
                String b64 = s.qrDataUrl.substring(s.qrDataUrl.indexOf(',') + 1);
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                ivQr.setImageBitmap(bmp);
                ivQr.setVisibility(View.VISIBLE);
                tvQrHint.setText("Scan from WhatsApp → Linked Devices → Link a Device, then tap Refresh Status.");
            } catch (Exception e) {
                ivQr.setVisibility(View.GONE);
                tvQrHint.setText("QR received — tap Refresh Status.");
            }
        } else {
            ivQr.setVisibility(View.GONE);
            tvQrHint.setText("Tap Connect & Generate QR to start a WhatsApp Web session on your PulseWA server.");
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
