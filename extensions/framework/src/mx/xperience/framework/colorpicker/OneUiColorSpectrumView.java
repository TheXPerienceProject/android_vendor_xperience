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

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.PathInterpolator;

/**
 * Samsung One UI 9 2D Hue/Saturation rounded spectrum picker view.
 */
public class OneUiColorSpectrumView extends View {

    public interface OnSpectrumChangedListener {
        void onSpectrumChanged(float hue, float saturation);
    }

    private static final int[] HUE_COLORS = new int[]{
            0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
            0xFF0000FF, 0xFFFF00FF, 0xFFFF0000
    };

    private final Paint mSpectrumPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mCursorFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mCursorOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mCursorInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();

    private float mCornerRadius;
    private float mHue = 0f;
    private float mSaturation = 1f;
    private float mValue = 1f;
    private float mCursorScale = 1f;
    private final ValueAnimator mCursorAnim = new ValueAnimator();
    private OnSpectrumChangedListener mListener;

    public OneUiColorSpectrumView(Context context) {
        this(context, null);
    }

    public OneUiColorSpectrumView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public OneUiColorSpectrumView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        mCornerRadius = 18f * density;

        mBorderPaint.setStyle(Paint.Style.STROKE);
        mBorderPaint.setStrokeWidth(1f * density);
        mBorderPaint.setColor(0x22FFFFFF);

        mCursorFillPaint.setStyle(Paint.Style.FILL);
        mCursorOuterPaint.setStyle(Paint.Style.STROKE);
        mCursorOuterPaint.setStrokeWidth(2.5f * density);
        mCursorOuterPaint.setColor(Color.WHITE);

        mCursorInnerPaint.setStyle(Paint.Style.STROKE);
        mCursorInnerPaint.setStrokeWidth(1f * density);
        mCursorInnerPaint.setColor(0x44000000);

        mCursorAnim.setDuration(180L);
        mCursorAnim.setInterpolator(new PathInterpolator(0.33f, 0f, 0.2f, 1f));
        mCursorAnim.addUpdateListener(anim -> {
            mCursorScale = (Float) anim.getAnimatedValue();
            invalidate();
        });
    }

    public void setOnSpectrumChangedListener(OnSpectrumChangedListener listener) {
        mListener = listener;
    }

    public void setHSV(float hue, float saturation, float value) {
        mHue = Math.max(0f, Math.min(360f, hue));
        mSaturation = Math.max(0f, Math.min(1f, saturation));
        mValue = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        mRect.set(0, 0, w, h);

        Shader hueShader = new LinearGradient(
                0f, 0f, w, 0f, HUE_COLORS, null, Shader.TileMode.CLAMP);
        Shader satShader = new LinearGradient(
                0f, 0f, 0f, h, Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP);
        mSpectrumPaint.setShader(new ComposeShader(hueShader, satShader, PorterDuff.Mode.SRC_OVER));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mRect.isEmpty()) return;

        canvas.drawRoundRect(mRect, mCornerRadius, mCornerRadius, mSpectrumPaint);
        canvas.drawRoundRect(mRect, mCornerRadius, mCornerRadius, mBorderPaint);

        float cx = (mHue / 360f) * mRect.width();
        float cy = mSaturation * mRect.height();

        float density = getResources().getDisplayMetrics().density;
        float radius = 10f * density * mCursorScale;

        int previewColor = Color.HSVToColor(new float[]{mHue, mSaturation, Math.max(0.25f, mValue)});
        mCursorFillPaint.setColor(previewColor);
        canvas.drawCircle(cx, cy, radius, mCursorFillPaint);
        canvas.drawCircle(cx, cy, radius + 1f * density, mCursorInnerPaint);
        canvas.drawCircle(cx, cy, radius, mCursorOuterPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || mRect.isEmpty()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                animateCursor(1.22f);
                updateFromTouch(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_MOVE:
                updateFromTouch(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                animateCursor(1.0f);
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void animateCursor(float target) {
        if (mCursorAnim.isRunning()) mCursorAnim.cancel();
        mCursorAnim.setFloatValues(mCursorScale, target);
        mCursorAnim.start();
    }

    private void updateFromTouch(float x, float y) {
        float clampedX = Math.max(0f, Math.min(mRect.width(), x));
        float clampedY = Math.max(0f, Math.min(mRect.height(), y));
        mHue = (clampedX / mRect.width()) * 360f;
        mSaturation = clampedY / mRect.height();
        invalidate();
        if (mListener != null) {
            mListener.onSpectrumChanged(mHue, mSaturation);
        }
    }
}
