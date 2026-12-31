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
    private TextView tvAccAvatar, tvAccName, tvAccRole, tvAccMeta;
    private View tbDevConsole, btnDashTeam, btnDashDevConsole;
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
        tbDevConsole = v.findViewById(R.id.tbDevConsole);
        btnDashTeam = v.findViewById(R.id.btnDashTeam);
        btnDashDevConsole = v.findViewById(R.id.btnDashDevConsole);

        // Wire sideways horizontal taskbar
        v.findViewById(R.id.tbInbox).setOnClickListener(x -> switchMainTab(R.id.nav_inbox));
        v.findViewById(R.id.tbTuition).setOnClickListener(x -> startActivity(new Intent(requireContext(), com.pulsewa.crm.TuitionActivity.class)));
        v.findViewById(R.id.tbShare).setOnClickListener(x -> switchMainTab(R.id.nav_share));
        v.findViewById(R.id.tbConnect).setOnClickListener(x -> switchMainTab(R.id.nav_connect));
        v.findViewById(R.id.tbAccount).setOnClickListener(x -> openMyAccountDialog());
        tbDevConsole.setOnClickListener(x -> startActivity(new Intent(requireContext(), com.pulsewa.crm.DevConsoleActivity.class)));

        // Wire Account + Dev Console block
        v.findViewById(R.id.btnDashMyAccount).setOnClickListener(x -> openMyAccountDialog());
        btnDashTeam.setOnClickListener(x -> startActivity(new Intent(requireContext(), com.pulsewa.crm.DevConsoleActivity.class)));
        btnDashDevConsole.setOnClickListener(x -> startActivity(new Intent(requireContext(), com.pulsewa.crm.DevConsoleActivity.class)));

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

    private void switchMainTab(int navId) {
        if (getActivity() instanceof com.pulsewa.crm.MainActivity) {
            ((com.pulsewa.crm.MainActivity) getActivity()).switchToTab(navId);
        }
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
        if (isDev) {
            tvAccRole.setBackgroundColor(requireContext().getColor(R.color.dev_bg));
            tvAccRole.setTextColor(requireContext().getColor(R.color.dev_ink));
        } else if (isAdmin) {
            tvAccRole.setBackgroundColor(requireContext().getColor(R.color.admin_soft));
            tvAccRole.setTextColor(requireContext().getColor(R.color.accent_dark));
        } else {
            tvAccRole.setBackgroundColor(requireContext().getColor(R.color.surface_alt));
            tvAccRole.setTextColor(requireContext().getColor(R.color.ink_2));
        }
        tvAccMeta.setText("@" + u.username + " · Team: " + PulseWaApp.auth().teamName(u.teamId));
        btnDashTeam.setVisibility((isDev || isAdmin) ? View.VISIBLE : View.GONE);
        btnDashDevConsole.setVisibility(isDev ? View.VISIBLE : View.GONE);
        tbDevConsole.setVisibility(isDev ? View.VISIBLE : View.GONE);
    }

    private void openMyAccountDialog() {
        com.pulsewa.crm.data.AuthManager.Account u = PulseWaApp.auth().getCurrentUser();
        if (u == null) return;
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(48, 28, 48, 12);

        TextView info = new TextView(requireContext());
        info.setText("@" + u.username + " · " + u.role.toUpperCase(java.util.Locale.ROOT)
                + " · Team: " + PulseWaApp.auth().teamName(u.teamId));
        info.setTextColor(requireContext().getColor(R.color.muted));
        info.setTextSize(12f);
        info.setPadding(0, 0, 0, 16);

        android.widget.EditText etDisplay = new android.widget.EditText(requireContext());
        etDisplay.setHint("Display Name");
        etDisplay.setText(u.displayName);

        android.widget.EditText etCurr = new android.widget.EditText(requireContext());
        etCurr.setHint("Current Password (to change password)");
        etCurr.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);

        android.widget.EditText etNew = new android.widget.EditText(requireContext());
        etNew.setHint("New Password (optional)");
        etNew.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);

        form.addView(info);
        form.addView(etDisplay);
        form.addView(etCurr);
        form.addView(etNew);

        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(requireContext())
                .setTitle("My Account")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        PulseWaApp.auth().updateOwnProfile(
                                etDisplay.getText().toString(),
                                etCurr.getText().toString(),
                                etNew.getText().toString()
                        );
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
