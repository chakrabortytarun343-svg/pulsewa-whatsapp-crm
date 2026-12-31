package com.pulsewa.crm.ui;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.pulsewa.crm.PulseWaApp;
import com.pulsewa.crm.R;
import com.pulsewa.crm.data.CrmRepository;
import com.pulsewa.crm.data.Models;

public class DashboardFragment extends Fragment {
    private int rangeDays = 14;
    private TextView tvMsgs, tvMsgsMeta, tvResp, tvRespMeta, tvChats, tvChatsMeta, tvPipe, tvPipeMeta;
    private TextView tvAccAvatar, tvAccName, tvAccRole, tvAccMeta, tvDashModePill;
    private View btnDashTeam, btnDashDevConsole;
    private BarChartView barChart;
    private HeatmapView heatmapView;
    private LinearLayout pipelineRows;
    private MaterialButton btn7, btn14, btn30;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_dashboard, container, false);
        tvMsgs = v.findViewById(R.id.tvKpiMsgs);
        tvMsgsMeta = v.findViewById(R.id.tvKpiMsgsMeta);
        tvResp = v.findViewById(R.id.tvKpiResp);
        tvRespMeta = v.findViewById(R.id.tvKpiRespMeta);
        tvChats = v.findViewById(R.id.tvKpiChats);
        tvChatsMeta = v.findViewById(R.id.tvKpiChatsMeta);
        tvPipe = v.findViewById(R.id.tvKpiPipe);
        tvPipeMeta = v.findViewById(R.id.tvKpiPipeMeta);
        barChart = v.findViewById(R.id.barChart);
        heatmapView = v.findViewById(R.id.heatmapView);
        pipelineRows = v.findViewById(R.id.pipelineRows);
        btn7 = v.findViewById(R.id.btnRange7);
        btn14 = v.findViewById(R.id.btnRange14);
        btn30 = v.findViewById(R.id.btnRange30);

        tvAccAvatar = v.findViewById(R.id.tvDashAccAvatar);
        tvAccName = v.findViewById(R.id.tvDashAccName);
        tvAccRole = v.findViewById(R.id.tvDashAccRole);
        tvAccMeta = v.findViewById(R.id.tvDashAccMeta);
        tvDashModePill = v.findViewById(R.id.tvDashModePill);
        btnDashTeam = v.findViewById(R.id.btnDashTeam);
        btnDashDevConsole = v.findViewById(R.id.btnDashDevConsole);

        // Wire Account + Dev Console + Sign Out block
        v.findViewById(R.id.btnDashMyAccount).setOnClickListener(x -> openMyAccountDialog());
        btnDashTeam.setOnClickListener(x -> startActivity(new Intent(requireContext(), com.pulsewa.crm.DevConsoleActivity.class)));
        btnDashDevConsole.setOnClickListener(x -> startActivity(new Intent(requireContext(), com.pulsewa.crm.DevConsoleActivity.class)));
        v.findViewById(R.id.btnDashSignOut).setOnClickListener(x -> {
            PulseWaApp.auth().logout();
            startActivity(new Intent(requireContext(), com.pulsewa.crm.LoginActivity.class));
            if (getActivity() != null) getActivity().finish();
        });

        btn7.setOnClickListener(x -> setRange(7));
        btn14.setOnClickListener(x -> setRange(14));
        btn30.setOnClickListener(x -> setRange(30));

        View btnExport = v.findViewById(R.id.btnShareReport);
        com.pulsewa.crm.data.AuthManager.Account curUser = PulseWaApp.auth().getCurrentUser();
        boolean canExport = curUser == null || "dev".equals(curUser.role) || "admin".equals(curUser.role) || curUser.canExport;
        btnExport.setEnabled(canExport);
        btnExport.setAlpha(canExport ? 1f : 0.45f);
        btnExport.setOnClickListener(x -> shareQuickReport());
        render();
        return v;
    }

    private String pendingSigBase64 = null;
    private android.widget.ImageView activeSigPreview = null;
    private TextView activeSigEmpty = null;
    private View activeSigRemoveBtn = null;

    private final androidx.activity.result.ActivityResultLauncher<String> sigPickerLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
                if (uri == null || getContext() == null) return;
                try {
                    String encoded = loadAndResizeSignature(uri);
                    if (encoded == null) {
                        android.widget.Toast.makeText(getContext(), "Could not read selected image", android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    pendingSigBase64 = encoded;
                    syncSigPreview(encoded);
                    android.widget.Toast.makeText(getContext(), "Signature selected — tap Save to apply", android.widget.Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    android.widget.Toast.makeText(getContext(), e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                }
            });

    private String loadAndResizeSignature(android.net.Uri uri) throws Exception {
        try (java.io.InputStream is = requireContext().getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            android.graphics.Bitmap raw = android.graphics.BitmapFactory.decodeStream(is);
            if (raw == null) return null;
            int maxW = 560, maxH = 200;
            float scale = Math.min(1f, Math.min(maxW / (float) raw.getWidth(), maxH / (float) raw.getHeight()));
            int tw = Math.max(1, Math.round(raw.getWidth() * scale));
            int th = Math.max(1, Math.round(raw.getHeight() * scale));
            android.graphics.Bitmap scaled = (scale < 1f)
                    ? android.graphics.Bitmap.createScaledBitmap(raw, tw, th, true)
                    : raw;
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, baos);
            if (baos.size() > 450 * 1024) {
                baos.reset();
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, baos);
            }
            if (scaled != raw) scaled.recycle();
            raw.recycle();
            if (baos.size() > 500 * 1024) {
                throw new Exception("Signature image is too large (max 500 KB).");
            }
            return android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP);
        }
    }

    private void syncSigPreview(String b64) {
        if (activeSigPreview == null || activeSigEmpty == null || activeSigRemoveBtn == null) return;
        if (b64 != null && !b64.trim().isEmpty()) {
            try {
                String raw = b64.contains(",") ? b64.substring(b64.indexOf(',') + 1) : b64;
                byte[] bytes = android.util.Base64.decode(raw, android.util.Base64.DEFAULT);
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bmp != null) {
                    activeSigPreview.setImageBitmap(bmp);
                    activeSigPreview.setVisibility(View.VISIBLE);
                    activeSigEmpty.setVisibility(View.GONE);
                    activeSigRemoveBtn.setVisibility(View.VISIBLE);
                    return;
                }
            } catch (Exception ignored) {}
        }
        activeSigPreview.setImageDrawable(null);
        activeSigPreview.setVisibility(View.GONE);
        activeSigEmpty.setVisibility(View.VISIBLE);
        activeSigRemoveBtn.setVisibility(View.GONE);
    }

    private void renderAccountBlock() {
        com.pulsewa.crm.data.AuthManager.Account u = PulseWaApp.auth().getCurrentUser();
        if (u == null) return;
        boolean isDev = "dev".equals(u.role);
        boolean isAdmin = "admin".equals(u.role);
        String name = u.displayName == null || u.displayName.isEmpty() ? u.username : u.displayName;
        tvAccAvatar.setText(name.substring(0, 1).toUpperCase(java.util.Locale.ROOT));
        tvAccName.setText(name);
        tvAccRole.setText(u.role.toUpperCase(java.util.Locale.ROOT));

        GradientDrawable rolePill = new GradientDrawable();
        rolePill.setCornerRadius(99f);
        if (isDev) {
            rolePill.setColor(requireContext().getColor(R.color.dev_bg));
            tvAccRole.setTextColor(requireContext().getColor(R.color.dev_ink));
        } else if (isAdmin) {
            rolePill.setColor(requireContext().getColor(R.color.admin_soft));
            tvAccRole.setTextColor(requireContext().getColor(R.color.accent_dark));
        } else {
            rolePill.setColor(requireContext().getColor(R.color.surface_alt));
            tvAccRole.setTextColor(requireContext().getColor(R.color.ink_2));
        }
        tvAccRole.setBackground(rolePill);

        boolean live = PulseWaApp.repo().isLiveMode();
        tvDashModePill.setText(live ? "Live WA" : "Demo");
        tvDashModePill.setBackgroundResource(live ? R.drawable.bg_pill_live : R.drawable.bg_pill_demo);
        tvDashModePill.setTextColor(requireContext().getColor(live ? R.color.accent : R.color.amber));

        String meta = "@" + u.username + " · " + PulseWaApp.auth().teamName(u.teamId);
        if (u.address != null && !u.address.isEmpty()) meta += " · " + u.address;
        if (u.signatureBase64 != null && !u.signatureBase64.isEmpty()) meta += " · Signed";
        tvAccMeta.setText(meta);
        btnDashTeam.setVisibility((isDev || isAdmin) ? View.VISIBLE : View.GONE);
        btnDashDevConsole.setVisibility(isDev ? View.VISIBLE : View.GONE);
    }

    private void openMyAccountDialog() {
        com.pulsewa.crm.data.AuthManager.Account u = PulseWaApp.auth().getCurrentUser();
        if (u == null) return;
        View form = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_my_account, null);

        TextView tvMeta = form.findViewById(R.id.tvMyAccMeta);
        tvMeta.setText("@" + u.username + " · " + u.role.toUpperCase(java.util.Locale.ROOT)
                + " · Team: " + PulseWaApp.auth().teamName(u.teamId));

        android.widget.EditText etDisplay = form.findViewById(R.id.etMyAccDisplay);
        etDisplay.setText(u.displayName);

        android.widget.EditText etAddress = form.findViewById(R.id.etMyAccAddress);
        etAddress.setText(u.address == null ? "" : u.address);

        android.widget.EditText etCurr = form.findViewById(R.id.etMyAccCurrentPw);
        android.widget.EditText etNew = form.findViewById(R.id.etMyAccNewPw);

        activeSigPreview = form.findViewById(R.id.ivMyAccSigPreview);
        activeSigEmpty = form.findViewById(R.id.tvMyAccSigEmpty);
        activeSigRemoveBtn = form.findViewById(R.id.btnMyAccRemoveSig);
        pendingSigBase64 = null;
        syncSigPreview(u.signatureBase64);

        form.findViewById(R.id.btnMyAccUploadSig).setOnClickListener(v -> sigPickerLauncher.launch("image/*"));
        activeSigRemoveBtn.setOnClickListener(v -> {
            pendingSigBase64 = "";
            syncSigPreview("");
            android.widget.Toast.makeText(requireContext(), "Signature will be removed on Save", android.widget.Toast.LENGTH_SHORT).show();
        });

        com.google.android.material.dialog.MaterialAlertDialogBuilder builder = DialogUi.styledBuilder(requireContext())
                .setTitle("My Account")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        PulseWaApp.auth().updateOwnProfile(
                                etDisplay.getText().toString(),
                                etAddress.getText().toString(),
                                pendingSigBase64,
                                etCurr.getText().toString(),
                                etNew.getText().toString()
                        );
                        pendingSigBase64 = null;
                        renderAccountBlock();
                        android.widget.Toast.makeText(requireContext(), "Account updated", android.widget.Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        android.widget.Toast.makeText(requireContext(), e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Sign Out", (d, w) -> {
                    PulseWaApp.auth().logout();
                    startActivity(new Intent(requireContext(), com.pulsewa.crm.LoginActivity.class));
                    if (getActivity() != null) getActivity().finish();
                });

        if ("dev".equals(u.role)) {
            builder.setNeutralButton("Dev Console", (d, w) ->
                    startActivity(new Intent(requireContext(), com.pulsewa.crm.DevConsoleActivity.class)));
        }
        builder.show();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() != null) render();
    }

    private void setRange(int days) {
        rangeDays = days;
        updateRangeButtons();
        render();
    }

    private void updateRangeButtons() {
        styleRangeBtn(btn7, rangeDays == 7);
        styleRangeBtn(btn14, rangeDays == 14);
        styleRangeBtn(btn30, rangeDays == 30);
    }

    private void styleRangeBtn(MaterialButton b, boolean active) {
        if (active) {
            b.setBackgroundColor(requireContext().getColor(R.color.accent));
            b.setTextColor(0xFFFFFFFF);
        } else {
            b.setBackgroundColor(0xFFFFFFFF);
            b.setTextColor(requireContext().getColor(R.color.ink_2));
        }
    }

    private void render() {
        renderAccountBlock();
        updateRangeButtons();
        Models.AnalyticsSummary a = PulseWaApp.repo().computeAnalytics(rangeDays);
        tvMsgs.setText(String.valueOf(a.totalMessages));
        tvMsgsMeta.setText(a.inboundMessages + " in · " + a.outboundMessages + " out (" + a.rangeDays + "d)");
        tvResp.setText(a.avgResponseMin + "m");
        tvRespMeta.setText(a.under5MinPct + "% under 5 min");
        tvChats.setText(String.valueOf(a.totalConversations));
        tvChatsMeta.setText(a.needsReplyCount + " need reply · " + a.unreadConversations + " unread");
        tvPipe.setText(CrmRepository.formatINR(a.pipelineValue));
        tvPipeMeta.setText("Won " + CrmRepository.formatINR(a.wonValue) + " (" + a.conversionRate + "%)");

        barChart.setData(a.daily);
        heatmapView.setData(a.heatmap);

        pipelineRows.removeAllViews();
        int maxCount = 1;
        for (Models.StageStat s : a.stages) if (s.count > maxCount) maxCount = s.count;
        for (Models.StageStat s : a.stages) {
            View row = LayoutInflater.from(getContext()).inflate(R.layout.item_pipeline_bar, pipelineRows, false);
            TextView tvLabel = row.findViewById(R.id.tvPipeLabel);
            TextView tvStat = row.findViewById(R.id.tvPipeStat);
            View fill = row.findViewById(R.id.viewPipeFill);
            View track = row.findViewById(R.id.viewPipeTrack);
            tvLabel.setText(s.label);
            tvStat.setText(s.count + " · " + CrmRepository.formatINR(s.value));
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(99f);
            gd.setColor(s.color);
            fill.setBackground(gd);
            float ratio = s.count / (float) maxCount;
            track.post(() -> {
                ViewGroup.LayoutParams lp = fill.getLayoutParams();
                lp.width = Math.max(s.count > 0 ? 12 : 0, Math.round(track.getWidth() * ratio));
                fill.setLayoutParams(lp);
            });
            pipelineRows.addView(row);
        }
    }

    private void shareQuickReport() {
        Models.AnalyticsSummary a = PulseWaApp.repo().computeAnalytics(rangeDays);
        String summary = "PulseWA CRM Quick Report (" + rangeDays + "d)\n"
                + "• Messages: " + a.totalMessages + " (" + a.inboundMessages + " in / " + a.outboundMessages + " out)\n"
                + "• Avg First Response: " + a.avgResponseMin + " min\n"
                + "• Conversations: " + a.totalConversations + " (" + a.needsReplyCount + " need reply)\n"
                + "• Open Pipeline: " + CrmRepository.formatINR(a.pipelineValue) + "\n"
                + "• Won Revenue: " + CrmRepository.formatINR(a.wonValue) + "\n\n"
                + PulseWaApp.repo().exportCsv(rangeDays);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "PulseWA WhatsApp CRM Report");
        send.putExtra(Intent.EXTRA_TEXT, summary);
        startActivity(Intent.createChooser(send, "Share Analytics Report"));
    }
}
