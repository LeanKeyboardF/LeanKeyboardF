package com.EdS.LeanKeyboardF.addons.resize;

import android.content.Context;
import android.content.res.Resources;
import android.inputmethodservice.Keyboard;
import android.inputmethodservice.Keyboard.Key;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import com.EdS.LeanKeyboardF.R;
import com.EdS.LeanKeyboardF.ime.LeanbackKeyboardView;
import com.EdS.LeanKeyboardF.utils.LeanKeyPreferences;

import java.util.Map;
import java.util.WeakHashMap;

public class ResizeableLeanbackKeyboardView extends LeanbackKeyboardView {
    // How much each Keyboard object has already been scaled in place. Keyboard
    // objects can outlive a view, so the scale is remembered with the object
    // itself - scaling is then always "from what it is now to what it should
    // be", never compounded (1.3 and then 1.5 must not become 1.95).
    private static final Map<Keyboard, Float> sAppliedScale = new WeakHashMap<>();
    // Never shrink the keys below this share of the normal size: below that
    // the labels get unreadable. A keyboard that still does not fit at this
    // size is the best the screen can show.
    private static final float MIN_FACTOR = 0.4f;

    private final LeanKeyPreferences mPrefs;
    private final int mKeyTextSizeOrigin;
    private final int mModeChangeTextSizeOrigin;
    // What the user asked for (Interface -> Size). Read once per view: the IME
    // rebuilds its views when the size level changes.
    private final float mRequestedFactor;

    public ResizeableLeanbackKeyboardView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mPrefs = LeanKeyPreferences.instance(getContext());
        mRequestedFactor = mPrefs.getKeyboardSizeFactor();
        mKeyTextSizeOrigin = mKeyTextSize;
        mModeChangeTextSizeOrigin = mModeChangeTextSize;
    }

    @Override
    public void setKeyboard(Keyboard keyboard) {
        if (keyboard == null) {
            super.setKeyboard(null);
            return;
        }

        // The size that really is used: the requested one, limited to what
        // fits on this screen. Up: the large size must not be cut off. Down:
        // the floating panel (keys + action column + Enter) must stay fully
        // inside the screen edge on narrow screens instead of being clipped.
        float factor = fitFactor(keyboard);
        mSizeScale = factor;

        if (Math.abs(factor - 1.0f) > 0.001f) {
            mKeyTextSize = Math.max(1, Math.round(mKeyTextSizeOrigin * factor));
            mModeChangeTextSize = Math.max(1, Math.round(mModeChangeTextSizeOrigin * factor));
        } else {
            mKeyTextSize = mKeyTextSizeOrigin;
            mModeChangeTextSize = mModeChangeTextSizeOrigin;
        }

        keyboard = updateKeyboard(keyboard, factor);

        mPaint.setTextSize(mKeyTextSize);

        super.setKeyboard(keyboard);
    }

    private Keyboard updateKeyboard(Keyboard keyboard, float factor) {
        applyScale(keyboard, factor);

        if (Math.abs(factor - 1.0f) < 0.001f) {
            return keyboard;
        }

        // A wrapper is needed for both directions: the plain Keyboard caches
        // its original width/height, so it would report the unscaled size to
        // the layout after the keys were scaled in place.
        KeyboardWrapper wrapper = KeyboardWrapper.from(keyboard, getContext());
        wrapper.setHeightFactor(factor);
        wrapper.setWidthFactor(factor);

        return wrapper;
    }

    // Scales the keys of this Keyboard object in place, relative to how much
    // they were scaled before.
    private static void applyScale(Keyboard keyboard, float target) {
        Float applied = sAppliedScale.get(keyboard);
        float from = applied == null ? 1.0f : applied;

        if (Math.abs(target - from) < 0.001f) {
            return;
        }

        float ratio = target / from;

        for (Key key : keyboard.getKeys()) {
            key.width = Math.round(key.width * ratio);
            key.height = Math.round(key.height * ratio);
            key.gap = Math.round(key.gap * ratio);
            key.x = Math.round(key.x * ratio);
            key.y = Math.round(key.y * ratio);
        }

        sAppliedScale.put(keyboard, target);
    }

    // The largest factor (at most the requested one, never below MIN_FACTOR)
    // at which the whole panel still fits the screen. The keys scale, but the
    // action buttons and the Enter button next to them do not, so their width
    // is reserved first. The normal keyboard is centred, so it needs that
    // room on both sides; the floating panel only on one.
    private float fitFactor(Keyboard keyboard) {
        // getMinWidth()/getHeight() of a plain Keyboard are its original,
        // unscaled sizes.
        float keysWidth = keyboard.getMinWidth();
        float keysHeight = keyboard.getHeight();

        Resources res = getResources();
        DisplayMetrics metrics = res.getDisplayMetrics();
        float density = metrics.density;
        boolean floating = mPrefs.isFloatingKeyboard();

        float factor = mRequestedFactor;

        if (keysWidth > 0) {
            // Enter has a guaranteed minimum width (enter_key_min_width); a
            // label longer than that is covered by the safety margin below.
            float side = res.getDimension(R.dimen.action_button_width)
                    + res.getDimension(R.dimen.enter_key_min_width);
            float margin = 24 * density;

            float available;
            if (floating) {
                float padding = 2 * res.getDimension(R.dimen.floating_keyboard_horizontal_padding);
                available = metrics.widthPixels - padding - side - margin;
            } else {
                available = metrics.widthPixels - 2 * side - margin;
            }

            if (available > 0) {
                factor = Math.min(factor, available / keysWidth);
            }
        }

        if (keysHeight > 0) {
            // Everything above/below the key rows inside the keyboard panel:
            // the suggestions row, the top spacing and the outer paddings.
            float fixedHeight;
            if (floating) {
                fixedHeight = res.getDimension(R.dimen.key_height)
                        + res.getDimension(R.dimen.keyboard_top_spacing)
                        + 2 * res.getDimension(R.dimen.floating_keyboard_top_padding)
                        + res.getDimension(R.dimen.keyboard_bottom_spacing)
                        + res.getDimension(R.dimen.floating_keyboard_bottom_margin)
                        + 16 * density;
            } else {
                fixedHeight = res.getDimension(R.dimen.key_height)
                        + res.getDimension(R.dimen.keyboard_top_spacing)
                        + res.getDimension(R.dimen.keyboard_bottom_spacing)
                        + 16 * density;
            }
            float available = metrics.heightPixels - fixedHeight;
            if (available > 0) {
                factor = Math.min(factor, available / keysHeight);
            }
        }

        return Math.max(MIN_FACTOR, Math.min(mRequestedFactor, factor));
    }
}
