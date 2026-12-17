/*
 * Copyright (C) 2016 The OmniROM Project
                 2023 The Evolution X Project
 * SPDX-License-Identifier: GPL-2.0-or-later
 */

package org.lineageos.settings.hbm;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceViewHolder;

import com.android.settingslib.widget.SliderPreference;
import com.google.android.material.slider.Slider;

import org.lineageos.settings.R;

public class AutoHBMTimePreference extends SliderPreference
        implements Slider.OnSliderTouchListener {

    private static final int MIN_VAL = HbmUtils.MIN_DISABLE_TIME;
    private static final int MAX_VAL = HbmUtils.MAX_DISABLE_TIME;
    private static final int STEP = 1;

    private TextView mSummaryView;

    public AutoHBMTimePreference(Context context, AttributeSet attrs) {
        super(context, attrs);

        setMin(MIN_VAL);
        setMax(MAX_VAL);
        setSliderIncrement(STEP);
        setShowSliderValue(true);
        setLabelFormater(value -> (int) value + " s");
        setExtraTouchListener(this);
    }

    @Override
    protected void onSetInitialValue(Object defaultValue) {
        final int value = HbmUtils.getDisableDelay(getContext());
        setValue(value);
        persistInt(value);
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);

        mSummaryView = (TextView) holder.findViewById(android.R.id.summary);
        if (mSummaryView != null) {
            mSummaryView.setVisibility(View.VISIBLE);
            updateSummaryView(getValue());
        }
    }

    @Override
    public void onStartTrackingTouch(@NonNull Slider slider) {
    }

    @Override
    public void onStopTrackingTouch(@NonNull Slider slider) {
        updateSummaryView((int) slider.getValue());
    }

    private void updateSummaryView(int value) {
        if (mSummaryView != null) {
            mSummaryView.setText(getContext().getString(
                    R.string.hbm_disable_time_summary, value));
        }
    }
}
