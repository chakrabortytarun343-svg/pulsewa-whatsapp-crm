package com.pulsewa.crm.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

public class HeatmapView extends View {
    private static final String[] DAYS = {"M", "T", "W", "T", "F", "S", "S"};
    private static final int[] SHADES = {0xFFEDF1EE, 0xFFC7E8DF, 0xFF79C9B6, 0xFF219B82, 0xFF006B56};

    private final Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int[][] matrix = new int[7][24];

    public HeatmapView(Context context) {
        super(context);
        init();
    }

    public HeatmapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        labelPaint.setColor(0xFF667781);
        labelPaint.setTextSize(sp(9.5f));
    }

    public void setData(int[][] matrix) {
        this.matrix = matrix == null ? new int[7][24] : matrix;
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
        float padL = dp(18);
        float padT = dp(16);
        float gap = dp(2.2f);
        float cellW = (getWidth() - padL - gap * 23) / 24f;
        float cellH = (getHeight() - padT - gap * 6) / 7f;
        if (cellW <= 0 || cellH <= 0) return;

        int maxVal = 1;
        for (int[] row : matrix) {
            for (int v : row) if (v > maxVal) maxVal = v;
        }

        labelPaint.setTextAlign(Paint.Align.CENTER);
        for (int h = 0; h < 24; h += 4) {
            float x = padL + h * (cellW + gap) + cellW / 2f;
            canvas.drawText(String.valueOf(h), x, dp(10), labelPaint);
        }

        labelPaint.setTextAlign(Paint.Align.LEFT);
        for (int d = 0; d < 7; d++) {
            float y = padT + d * (cellH + gap);
            canvas.drawText(DAYS[d], dp(2), y + cellH * 0.72f, labelPaint);
            for (int h = 0; h < 24; h++) {
                int v = matrix[d][h];
                int level = v == 0 ? 0 : Math.min(4, (int) Math.ceil((v * 4.0) / maxVal));
                cellPaint.setColor(SHADES[level]);
                float x = padL + h * (cellW + gap);
                rect.set(x, y, x + cellW, y + cellH);
                canvas.drawRoundRect(rect, dp(2), dp(2), cellPaint);
            }
        }
    }
}
