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
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Pill-shaped gradient slider used for Luminosity (Value) and Opacity (Alpha) in the
 * One UI 9 Color Picker dialog.
 */
public class OneUiGradientBarView extends View {

    public interface OnProgressChangedListener {
        void onProgressChanged(float progress);
    }

    public static final int MODE_VALUE = 0;
    public static final int MODE_ALPHA = 1;

    private final Paint mBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mThumbFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mThumbRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mThumbShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mBarRect = new RectF();
    private final Path mClipPath = new Path();

    private AlphaPatternDrawable mAlphaPattern;
    private int mMode = MODE_VALUE;
    private int mBaseColor = Color.RED;
    private float mProgress = 1f;
    private boolean mPressed = false;
    private OnProgressChangedListener mListener;

    public OneUiGradientBarView(Context context) {
        this(context, null);
    }

    public OneUiGradientBarView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public OneUiGradientBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;

        mBarPaint.setStyle(Paint.Style.FILL);
        mBorderPaint.setStyle(Paint.Style.STROKE);
        mBorderPaint.setStrokeWidth(1f * density);
        mBorderPaint.setColor(0x28888888);

        mThumbFillPaint.setStyle(Paint.Style.FILL);
        mThumbRingPaint.setStyle(Paint.Style.STROKE);
        mThumbRingPaint.setStrokeWidth(2.5f * density);
        mThumbRingPaint.setColor(Color.WHITE);
        mThumbShadowPaint.setStyle(Paint.Style.FILL);
        mThumbShadowPaint.setColor(0x33000000);
    }

    public void setMode(int mode) {
        mMode = mode;
        rebuildShader();
        invalidate();
    }

    public void setBaseColor(int color) {
        mBaseColor = color | 0xFF000000;
        rebuildShader();
        invalidate();
    }

    public void setProgress(float progress) {
        mProgress = Math.max(0f, Math.min(1f, progress));
        invalidate();
    }

    public float getProgress() {
        return mProgress;
    }

    public void setOnProgressChangedListener(OnProgressChangedListener listener) {
        mListener = listener;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        float density = getResources().getDisplayMetrics().density;
        float padH = 12f * density;
        float barH = 16f * density;
        float top = (h - barH) / 2f;
        mBarRect.set(padH, top, w - padH, top + barH);

        mClipPath.reset();
        mClipPath.addRoundRect(mBarRect, barH / 2f, barH / 2f, Path.Direction.CW);

        mAlphaPattern = new AlphaPatternDrawable((int) (4f * density));
        mAlphaPattern.setBounds(
                Math.round(mBarRect.left), Math.round(mBarRect.top),
                Math.round(mBarRect.right), Math.round(mBarRect.bottom));
        rebuildShader();
    }

    private void rebuildShader() {
        if (mBarRect.isEmpty()) return;
        int startColor = (mMode == MODE_VALUE) ? Color.BLACK : (mBaseColor & 0x00FFFFFF);
        int endColor = mBaseColor;
        mBarPaint.setShader(new LinearGradient(
                mBarRect.left, 0f, mBarRect.right, 0f,
                startColor, endColor, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mBarRect.isEmpty()) return;
        float radius = mBarRect.height() / 2f;

        if (mMode == MODE_ALPHA && mAlphaPattern != null) {
            canvas.save();
            canvas.clipPath(mClipPath);
            mAlphaPattern.draw(canvas);
            canvas.restore();
        }

        canvas.drawRoundRect(mBarRect, radius, radius, mBarPaint);
        canvas.drawRoundRect(mBarRect, radius, radius, mBorderPaint);

        float density = getResources().getDisplayMetrics().density;
        float thumbX = mBarRect.left + mBarRect.width() * mProgress;
        float cy = mBarRect.centerY();
        float thumbR = (mPressed ? 11.5f : 10f) * density;

        int thumbColor = (mMode == MODE_VALUE)
                ? interpolateColor(Color.BLACK, mBaseColor, mProgress)
                : interpolateColor(0x00000000, mBaseColor, mProgress);
        if (mMode == MODE_ALPHA) {
            thumbColor = mBaseColor;
        }
        canvas.drawCircle(thumbX, cy + 1f * density, thumbR + 1.5f * density, mThumbShadowPaint);
        mThumbFillPaint.setColor(thumbColor);
        canvas.drawCircle(thumbX, cy, thumbR, mThumbFillPaint);
        canvas.drawCircle(thumbX, cy, thumbR, mThumbRingPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || mBarRect.isEmpty()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                mPressed = true;
                updateFromX(event.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                updateFromX(event.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                mPressed = false;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void updateFromX(float x) {
        float clamped = Math.max(mBarRect.left, Math.min(mBarRect.right, x));
        mProgress = (clamped - mBarRect.left) / mBarRect.width();
        invalidate();
        if (mListener != null) {
            mListener.onProgressChanged(mProgress);
        }
    }

    private static int interpolateColor(int c0, int c1, float t) {
        int a = Math.round(Color.alpha(c0) + (Color.alpha(c1) - Color.alpha(c0)) * t);
        int r = Math.round(Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t);
        int g = Math.round(Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t);
        int b = Math.round(Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t);
        return Color.argb(a, r, g, b);
    }
}
