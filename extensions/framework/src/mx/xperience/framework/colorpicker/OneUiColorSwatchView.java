/*
 * Copyright (C) 2026 The XPerience Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package mx.xperience.framework.colorpicker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Samsung One UI 9 styled Swatch grid view displaying curated tonal color columns
 * and grayscale steps with an animated selection ring.
 */
public class OneUiColorSwatchView extends View {

    public interface OnSwatchSelectedListener {
        void onSwatchSelected(int color);
    }

    private static final int COLS = 11;
    private static final int ROWS = 6;

    private static final int[] SWATCHES = new int[] {
        // Row 1: Light pastels
        0xFFFFFFFF, 0xFFFFCDD2, 0xFFFFE0B2, 0xFFFFF9C4, 0xFFDCEDC8, 0xFFB2DFDB,
        0xFFB2EBF2, 0xFFBBDEFB, 0xFFC5CAE9, 0xFFE1BEE7, 0xFFF8BBD0,
        // Row 2: Soft accents
        0xFFE0E0E0, 0xFFEF9A9A, 0xFFFFCC80, 0xFFFFF59D, 0xFFC5E1A5, 0xFF80CBC4,
        0xFF80DEEA, 0xFF90CAF9, 0xFF9FA8DA, 0xFFCE93D8, 0xFFF48FB1,
        // Row 3: Mid-vibrant
        0xFFBDBDBD, 0xFFE57373, 0xFFFFB74D, 0xFFFFF176, 0xFFAED581, 0xFF4DB6AC,
        0xFF4DD0E1, 0xFF64B5F6, 0xFF7986CB, 0xFFBA68C8, 0xFFF06292,
        // Row 4: Vivid One UI primaries
        0xFF9E9E9E, 0xFFF44336, 0xFFFF9800, 0xFFFFEB3B, 0xFF8BC34A, 0xFF009688,
        0xFF00BCD4, 0xFF2196F3, 0xFF3F51B5, 0xFF9C27B0, 0xFFE91E63,
        // Row 5: Deep tones
        0xFF616161, 0xFFD32F2F, 0xFFF57C00, 0xFFFBC02D, 0xFF689F38, 0xFF00796B,
        0xFF0097A7, 0xFF1976D2, 0xFF303F9F, 0xFF7B1FA2, 0xFFC2185B,
        // Row 6: Dark tones
        0xFF000000, 0xFFB71C1C, 0xFFE65100, 0xFFF57F17, 0xFF33691E, 0xFF004D40,
        0xFF006064, 0xFF0D47A1, 0xFF1A237E, 0xFF4A148C, 0xFF880E4F
    };

    private final Paint mSwatchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSelectedOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSelectedInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int mSelectedRgb = 0xFFFFFFFF;
    private int mPressedIndex = -1;
    private OnSwatchSelectedListener mListener;

    public OneUiColorSwatchView(Context context) {
        this(context, null);
    }

    public OneUiColorSwatchView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public OneUiColorSwatchView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;

        mSwatchPaint.setStyle(Paint.Style.FILL);

        mBorderPaint.setStyle(Paint.Style.STROKE);
        mBorderPaint.setStrokeWidth(1f * density);
        mBorderPaint.setColor(0x22888888);

        mSelectedOuterPaint.setStyle(Paint.Style.STROKE);
        mSelectedOuterPaint.setStrokeWidth(2.4f * density);

        mSelectedInnerPaint.setStyle(Paint.Style.STROKE);
        mSelectedInnerPaint.setStrokeWidth(1.6f * density);
        mSelectedInnerPaint.setColor(Color.WHITE);
    }

    public void setOnSwatchSelectedListener(OnSwatchSelectedListener listener) {
        mListener = listener;
    }

    public void setSelectedColor(int color) {
        int rgb = color & 0x00FFFFFF;
        if (mSelectedRgb != rgb) {
            mSelectedRgb = rgb;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float padH = getPaddingLeft();
        float padV = getPaddingTop();
        float availW = getWidth() - padH - getPaddingRight();
        float availH = getHeight() - padV - getPaddingBottom();
        if (availW <= 0f || availH <= 0f) {
            return;
        }

        float cellW = availW / COLS;
        float cellH = availH / ROWS;
        float maxRadius = Math.min(cellW, cellH) * 0.38f;
        float density = getResources().getDisplayMetrics().density;

        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int idx = r * COLS + c;
                int color = SWATCHES[idx];
                float cx = padH + (c + 0.5f) * cellW;
                float cy = padV + (r + 0.5f) * cellH;

                boolean selected = (color & 0x00FFFFFF) == mSelectedRgb;
                float radius = idx == mPressedIndex ? maxRadius * 0.88f : maxRadius;

                mSwatchPaint.setColor(color);
                canvas.drawCircle(cx, cy, radius, mSwatchPaint);
                canvas.drawCircle(cx, cy, radius, mBorderPaint);

                if (selected) {
                    boolean darkSwatch = isColorDark(color);
                    mSelectedOuterPaint.setColor(darkSwatch ? 0xFFFFFFFF : 0xFF222222);
                    mSelectedInnerPaint.setColor(darkSwatch ? 0xFF222222 : 0xFFFFFFFF);
                    canvas.drawCircle(cx, cy, radius + 2.2f * density, mSelectedOuterPaint);
                    canvas.drawCircle(cx, cy, radius - 1.5f * density, mSelectedInnerPaint);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int idx = hitTest(event.getX(), event.getY());
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                mPressedIndex = idx;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mPressedIndex != idx) {
                    mPressedIndex = idx;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (idx >= 0) {
                    int chosen = SWATCHES[idx];
                    mSelectedRgb = chosen & 0x00FFFFFF;
                    if (mListener != null) {
                        mListener.onSwatchSelected(chosen);
                    }
                }
                mPressedIndex = -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                mPressedIndex = -1;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }

    private int hitTest(float x, float y) {
        float padH = getPaddingLeft();
        float padV = getPaddingTop();
        float availW = getWidth() - padH - getPaddingRight();
        float availH = getHeight() - padV - getPaddingBottom();
        if (availW <= 0f || availH <= 0f) {
            return -1;
        }
        int c = (int) ((x - padH) / (availW / COLS));
        int r = (int) ((y - padV) / (availH / ROWS));
        if (c < 0 || c >= COLS || r < 0 || r >= ROWS) {
            return -1;
        }
        return r * COLS + c;
    }

    private static boolean isColorDark(int color) {
        double lum = (0.299 * Color.red(color) + 0.587 * Color.green(color)
                + 0.114 * Color.blue(color)) / 255.0;
        return lum < 0.55;
    }
}
