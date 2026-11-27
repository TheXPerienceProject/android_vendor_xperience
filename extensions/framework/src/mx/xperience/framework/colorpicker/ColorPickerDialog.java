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

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import mx.xperience.framework.R;
import mx.xperience.framework.util.VibrationUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Samsung One UI 9 styled Color Picker dialog replacing the legacy Margaritov picker
 * while preserving 100% API compatibility across XPerience / RainbowUnicorn.
 */
public class ColorPickerDialog extends AlertDialog {

    private static final String PREF_NAME = "xpe_oneui_color_picker_prefs";
    private static final String PREF_RECENT = "recent_colors";
    private static final int MAX_RECENT = 6;

    public interface OnColorChangedListener {
        void onColorChanged(int color);
    }

    private final Context mContext;
    private OnColorChangedListener mListener;

    private OneUiColorSpectrumView mSpectrumView;
    private OneUiColorSwatchView mSwatchView;
    private OneUiGradientBarView mValueBar;
    private OneUiGradientBarView mAlphaBar;
    private TextView mTabSpectrum;
    private TextView mTabSwatches;
    private View mOldColorView;
    private View mNewColorView;
    private EditText mHexInput;
    private EditText mRedInput;
    private EditText mGreenInput;
    private EditText mBlueInput;
    private LinearLayout mRecentRow;
    private TextView mRecentLabel;

    private int mInitialColor;
    private int mCurrentColor;
    private final float[] mHsv = new float[]{0f, 1f, 1f};
    private int mAlpha = 255;
    private boolean mAlphaSliderVisible = false;
    private boolean mUpdatingInputs = false;
    private int mActiveTab = 0;

    public ColorPickerDialog(Context context, int initialColor) {
        super(context);
        mContext = context;
        init(initialColor);
    }

    private void init(int color) {
        mInitialColor = color;
        mCurrentColor = color;
        Color.colorToHSV(color, mHsv);
        mAlpha = Color.alpha(color);

        if (getWindow() != null) {
            getWindow().setFormat(PixelFormat.RGBA_8888);
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            setUp();
        }
    }

    private void setUp() {
        LayoutInflater inflater = (LayoutInflater) getContext().getSystemService(
                Context.LAYOUT_INFLATER_SERVICE);
        if (inflater == null) return;

        View layout = inflater.inflate(R.layout.oneui_color_picker_dialog, null);
        float density = mContext.getResources().getDisplayMetrics().density;
        boolean dark = isDarkMode();
        int accent = resolveMonetAccent();

        LinearLayout tabContainer = layout.findViewById(R.id.oneui_cp_tab_container);
        tabContainer.setBackground(makeRoundedRect(
                dark ? 0x18FFFFFF : 0x12000000, 20f * density, 0));

        mTabSpectrum = layout.findViewById(R.id.oneui_cp_tab_spectrum);
        mTabSwatches = layout.findViewById(R.id.oneui_cp_tab_swatches);
        mSpectrumView = layout.findViewById(R.id.oneui_cp_spectrum);
        mSwatchView = layout.findViewById(R.id.oneui_cp_swatches);
        mValueBar = layout.findViewById(R.id.oneui_cp_value_bar);
        mAlphaBar = layout.findViewById(R.id.oneui_cp_alpha_bar);
        mOldColorView = layout.findViewById(R.id.oneui_cp_old_color);
        mNewColorView = layout.findViewById(R.id.oneui_cp_new_color);
        mHexInput = layout.findViewById(R.id.oneui_cp_hex);
        mRedInput = layout.findViewById(R.id.oneui_cp_red);
        mGreenInput = layout.findViewById(R.id.oneui_cp_green);
        mBlueInput = layout.findViewById(R.id.oneui_cp_blue);
        mRecentRow = layout.findViewById(R.id.oneui_cp_recent_row);
        mRecentLabel = layout.findViewById(R.id.oneui_cp_recent_label);

        View previewGroup = layout.findViewById(R.id.oneui_cp_preview_group);
        previewGroup.setClipToOutline(true);
        previewGroup.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 22f * density);
            }
        });

        int inputBgColor = dark ? 0x16FFFFFF : 0x0E000000;
        mHexInput.setBackground(makeRoundedRect(inputBgColor, 14f * density, 0));
        mRedInput.setBackground(makeRoundedRect(inputBgColor, 12f * density, 0));
        mGreenInput.setBackground(makeRoundedRect(inputBgColor, 12f * density, 0));
        mBlueInput.setBackground(makeRoundedRect(inputBgColor, 12f * density, 0));

        TextView cancelBtn = layout.findViewById(R.id.oneui_cp_cancel);
        TextView doneBtn = layout.findViewById(R.id.oneui_cp_done);
        cancelBtn.setBackground(makeRoundedRect(dark ? 0x1AFFFFFF : 0x10000000, 22f * density, 0));
        doneBtn.setBackground(makeRoundedRect(accent, 22f * density, 0));
        doneBtn.setTextColor(isColorLight(accent) ? 0xFF111111 : Color.WHITE);

        mValueBar.setMode(OneUiGradientBarView.MODE_VALUE);
        mAlphaBar.setMode(OneUiGradientBarView.MODE_ALPHA);
        mAlphaBar.setVisibility(mAlphaSliderVisible ? View.VISIBLE : View.GONE);

        mTabSpectrum.setOnClickListener(v -> selectTab(0));
        mTabSwatches.setOnClickListener(v -> selectTab(1));

        mSpectrumView.setOnSpectrumChangedListener((h, s) -> {
            mHsv[0] = h;
            mHsv[1] = s;
            applyHsvChange();
        });

        mSwatchView.setOnSwatchSelectedListener(c -> {
            VibrationUtils.doHapticFeedback(mContext, VibrationEffect.EFFECT_CLICK);
            setColorInternal((mAlpha << 24) | (c & 0x00FFFFFF), true);
        });

        mValueBar.setOnProgressChangedListener(progress -> {
            mHsv[2] = progress;
            applyHsvChange();
        });

        mAlphaBar.setOnProgressChangedListener(progress -> {
            mAlpha = Math.round(progress * 255f);
            applyHsvChange();
        });

        mOldColorView.setOnClickListener(v -> {
            VibrationUtils.doHapticFeedback(mContext, VibrationEffect.EFFECT_CLICK);
            setColorInternal(mInitialColor, true);
        });

        mNewColorView.setOnClickListener(v -> confirmAndDismiss());
        doneBtn.setOnClickListener(v -> confirmAndDismiss());
        cancelBtn.setOnClickListener(v -> {
            VibrationUtils.doHapticFeedback(mContext, VibrationEffect.EFFECT_CLICK);
            dismiss();
        });

        setupTextInputs();
        populateRecentColors(density);
        selectTab(0);

        mOldColorView.setBackgroundColor(mInitialColor);
        setColorInternal(mCurrentColor, true);

        setView(layout);
    }

    @Override
    protected void onStart() {
        super.onStart();
        Window window = getWindow();
        if (window != null) {
            WindowManager wm = (WindowManager) mContext.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null && wm.isCrossWindowBlurEnabled()) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                window.setBackgroundBlurRadius(56);
                WindowManager.LayoutParams lp = window.getAttributes();
                lp.setBlurBehindRadius(36);
                window.setAttributes(lp);
            }
        }
    }

    private void selectTab(int index) {
        mActiveTab = index;
        float density = mContext.getResources().getDisplayMetrics().density;
        boolean dark = isDarkMode();
        int activeBg = dark ? 0x2FFFFFFF : Color.WHITE;
        int activeText = dark ? Color.WHITE : 0xFF111111;
        int inactiveText = dark ? 0xAAFFFFFF : 0x88000000;

        if (index == 0) {
            mTabSpectrum.setBackground(makeRoundedRect(activeBg, 16f * density, 0));
            mTabSpectrum.setTextColor(activeText);
            mTabSwatches.setBackground(null);
            mTabSwatches.setTextColor(inactiveText);
            mSpectrumView.setVisibility(View.VISIBLE);
            mSwatchView.setVisibility(View.GONE);
        } else {
            mTabSwatches.setBackground(makeRoundedRect(activeBg, 16f * density, 0));
            mTabSwatches.setTextColor(activeText);
            mTabSpectrum.setBackground(null);
            mTabSpectrum.setTextColor(inactiveText);
            mSpectrumView.setVisibility(View.GONE);
            mSwatchView.setVisibility(View.VISIBLE);
        }
    }

    private void applyHsvChange() {
        int rgb = Color.HSVToColor(mHsv);
        mCurrentColor = (mAlpha << 24) | (rgb & 0x00FFFFFF);
        syncUi(false);
    }

    private void setColorInternal(int color, boolean syncBars) {
        mCurrentColor = color;
        Color.colorToHSV(color, mHsv);
        mAlpha = Color.alpha(color);
        syncUi(syncBars);
    }

    private void syncUi(boolean syncBars) {
        int fullSatColor = Color.HSVToColor(new float[]{mHsv[0], mHsv[1], 1.0f});
        mSpectrumView.setHSV(mHsv[0], mHsv[1], mHsv[2]);
        mSwatchView.setSelectedColor(mCurrentColor);
        mValueBar.setBaseColor(fullSatColor);
        mAlphaBar.setBaseColor(mCurrentColor | 0xFF000000);
        if (syncBars) {
            mValueBar.setProgress(mHsv[2]);
            mAlphaBar.setProgress(mAlpha / 255f);
        }
        mNewColorView.setBackgroundColor(mCurrentColor);

        mUpdatingInputs = true;
        try {
            String hex = mAlphaSliderVisible
                    ? String.format("#%08X", mCurrentColor)
                    : String.format("#%06X", (mCurrentColor & 0x00FFFFFF));
            if (!hex.equalsIgnoreCase(mHexInput.getText().toString())) {
                mHexInput.setText(hex);
                mHexInput.setSelection(hex.length());
            }
            mRedInput.setText(String.valueOf(Color.red(mCurrentColor)));
            mGreenInput.setText(String.valueOf(Color.green(mCurrentColor)));
            mBlueInput.setText(String.valueOf(Color.blue(mCurrentColor)));
        } finally {
            mUpdatingInputs = false;
        }
    }

    private void setupTextInputs() {
        mHexInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (mUpdatingInputs) return;
                String raw = s.toString().trim();
                if (!raw.startsWith("#")) raw = "#" + raw;
                if (raw.length() == 7 || raw.length() == 9) {
                    try {
                        int parsed = Color.parseColor(raw);
                        if (raw.length() == 7) {
                            parsed = (mAlpha << 24) | (parsed & 0x00FFFFFF);
                        }
                        mUpdatingInputs = true;
                        setColorInternal(parsed, true);
                    } catch (IllegalArgumentException ignored) {
                    } finally {
                        mUpdatingInputs = false;
                    }
                }
            }
        });

        TextWatcher rgbWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (mUpdatingInputs) return;
                try {
                    int r = clampByte(mRedInput.getText().toString());
                    int g = clampByte(mGreenInput.getText().toString());
                    int b = clampByte(mBlueInput.getText().toString());
                    mUpdatingInputs = true;
                    setColorInternal(Color.argb(mAlpha, r, g, b), true);
                } catch (NumberFormatException ignored) {
                } finally {
                    mUpdatingInputs = false;
                }
            }
        };
        mRedInput.addTextChangedListener(rgbWatcher);
        mGreenInput.addTextChangedListener(rgbWatcher);
        mBlueInput.addTextChangedListener(rgbWatcher);
    }

    private static int clampByte(String text) {
        if (text == null || text.isEmpty()) throw new NumberFormatException();
        int val = Integer.parseInt(text);
        return Math.max(0, Math.min(255, val));
    }

    private void populateRecentColors(float density) {
        List<Integer> recent = loadRecentColors();
        if (recent.isEmpty()) {
            mRecentLabel.setVisibility(View.GONE);
            mRecentRow.setVisibility(View.GONE);
            return;
        }
        mRecentLabel.setVisibility(View.VISIBLE);
        mRecentRow.setVisibility(View.VISIBLE);
        mRecentRow.removeAllViews();

        int size = Math.round(30f * density);
        int margin = Math.round(10f * density);
        for (int color : recent) {
            View chip = new View(mContext);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMarginEnd(margin);
            lp.gravity = Gravity.CENTER_VERTICAL;
            chip.setLayoutParams(lp);
            chip.setBackground(makeRoundedRect(color, size / 2f, 0x33888888));
            chip.setOnClickListener(v -> {
                VibrationUtils.doHapticFeedback(mContext, VibrationEffect.EFFECT_CLICK);
                setColorInternal(color, true);
            });
            mRecentRow.addView(chip);
        }
    }

    private List<Integer> loadRecentColors() {
        List<Integer> list = new ArrayList<>();
        SharedPreferences prefs = mContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(PREF_RECENT, "");
        if (raw == null || raw.isEmpty()) return list;
        for (String part : raw.split(",")) {
            try {
                if (!part.isEmpty()) list.add(Integer.parseInt(part));
            } catch (NumberFormatException ignored) {
            }
        }
        return list;
    }

    private void saveRecentColor(int color) {
        List<Integer> list = loadRecentColors();
        list.remove(Integer.valueOf(color));
        list.add(0, color);
        if (list.size() > MAX_RECENT) {
            list = list.subList(0, MAX_RECENT);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(list.get(i));
        }
        mContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_RECENT, sb.toString())
                .apply();
    }

    private void confirmAndDismiss() {
        saveRecentColor(mCurrentColor);
        if (mListener != null) {
            mListener.onColorChanged(mCurrentColor);
        }
        VibrationUtils.doHapticFeedback(mContext, VibrationEffect.EFFECT_CLICK);
        dismiss();
    }

    public void setAlphaSliderVisible(boolean visible) {
        mAlphaSliderVisible = visible;
        if (mAlphaBar != null) {
            mAlphaBar.setVisibility(visible ? View.VISIBLE : View.GONE);
            syncUi(true);
        }
    }

    public void setOnColorChangedListener(OnColorChangedListener listener) {
        mListener = listener;
    }

    public int getColor() {
        return mCurrentColor;
    }

    @NonNull
    @Override
    public Bundle onSaveInstanceState() {
        Bundle state = super.onSaveInstanceState();
        state.putInt("old_color", mInitialColor);
        state.putInt("new_color", mCurrentColor);
        state.putInt("active_tab", mActiveTab);
        dismiss();
        return state;
    }

    @Override
    public void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        mInitialColor = savedInstanceState.getInt("old_color", mInitialColor);
        int restored = savedInstanceState.getInt("new_color", mCurrentColor);
        if (mOldColorView != null) {
            mOldColorView.setBackgroundColor(mInitialColor);
        }
        setColorInternal(restored, true);
        selectTab(savedInstanceState.getInt("active_tab", 0));
    }

    private int resolveMonetAccent() {
        TypedValue tv = new TypedValue();
        if (mContext.getTheme().resolveAttribute(android.R.attr.colorControlActivated, tv, true)
                && tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return tv.data;
        }
        if (mContext.getTheme().resolveAttribute(android.R.attr.colorAccent, tv, true)
                && tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return tv.data;
        }
        return mContext.getResources().getColor(
                isDarkMode()
                        ? android.R.color.system_accent1_200
                        : android.R.color.system_accent1_600,
                mContext.getTheme());
    }

    private boolean isDarkMode() {
        return (mContext.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static boolean isColorLight(int color) {
        double lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return lum > 165;
    }

    private static GradientDrawable makeRoundedRect(int fillColor, float radiusPx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(radiusPx);
        if (strokeColor != 0) {
            d.setStroke(2, strokeColor);
        }
        return d;
    }
}
