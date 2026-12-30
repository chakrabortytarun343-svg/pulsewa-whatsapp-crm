package com.pulsewa.crm.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.pulsewa.crm.data.Models;

import java.util.ArrayList;
import java.util.List;

public class BarChartView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();
    private List<Models.DailyPoint> points = new ArrayList<>();

    public BarChartView(Context context) {
        super(context);
        init();
    }

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        gridPaint.setColor(0xFFE5EAE6);
        gridPaint.setStrokeWidth(dp(1));
        inPaint.setColor(0xFF008069);
        outPaint.setColor(0xFF0EA5E9);
        textPaint.setColor(0xFF667781);
        textPaint.setTextSize(sp(10.5f));
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<Models.DailyPoint> data) {
        this.points = data == null ? new ArrayList<>() : data;
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (points.isEmpty()) return;

        float padL = dp(24);
        float padR = dp(8);
        float padT = dp(10);
        float padB = dp(22);
        float innerW = getWidth() - padL - padR;
        float innerH = getHeight() - padT - padB;
        if (innerW <= 0 || innerH <= 0) return;

        int maxVal = 4;
        for (Models.DailyPoint p : points) {
            if (p.inbound > maxVal) maxVal = p.inbound;
            if (p.outbound > maxVal) maxVal = p.outbound;
        }

        textPaint.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i <= 2; i++) {
            float f = i / 2f;
            float y = padT + innerH * (1f - f);
            canvas.drawLine(padL, y, getWidth() - padR, y, gridPaint);
            canvas.drawText(String.valueOf(Math.round(maxVal * f)), padL - dp(6), y + dp(3.5f), textPaint);
        }

        float slot = innerW / points.size();
        float barW = Math.min(dp(11), Math.max(dp(3), slot * 0.34f));
        float r = dp(3);
        int step = points.size() <= 10 ? 1 : (points.size() <= 16 ? 2 : 5);
        textPaint.setTextAlign(Paint.Align.CENTER);

        for (int i = 0; i < points.size(); i++) {
            Models.DailyPoint p = points.get(i);
            float cx = padL + i * slot + slot / 2f;

            float hIn = (p.inbound / (float) maxVal) * innerH;
            float hOut = (p.outbound / (float) maxVal) * innerH;

            if (hIn > 0) {
                barRect.set(cx - barW - dp(1), padT + innerH - hIn, cx - dp(1), padT + innerH);
                canvas.drawRoundRect(barRect, r, r, inPaint);
            }
            if (hOut > 0) {
                barRect.set(cx + dp(1), padT + innerH - hOut, cx + barW + dp(1), padT + innerH);
                canvas.drawRoundRect(barRect, r, r, outPaint);
            }
            if (i % step == 0 || i == points.size() - 1) {
                canvas.drawText(p.label, cx, getHeight() - dp(5), textPaint);
            }
        }
    }
}
