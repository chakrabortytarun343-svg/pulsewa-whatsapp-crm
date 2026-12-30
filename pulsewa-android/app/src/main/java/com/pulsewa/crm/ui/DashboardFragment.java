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
