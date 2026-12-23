package com.EdS.LeanKeyboardF.addons.resize;

import android.content.Context;
import android.inputmethodservice.Keyboard;
import androidx.annotation.Nullable;
import com.EdS.LeanKeyboardF.ime.LeanbackKeyboardContainer;
import com.EdS.LeanKeyboardF.R;

import java.util.List;

public class KeyboardWrapper extends Keyboard {
    private Keyboard mKeyboard;
    private int mHeight = -1;
    private float mHeightFactor = 1.0f;
    private float mWidthFactor = 1.0f;

    public KeyboardWrapper(Context context, int xmlLayoutResId) {
        super(context, xmlLayoutResId);
    }

    public KeyboardWrapper(Context context, int xmlLayoutResId, int modeId, int width, int height) {
        super(context, xmlLayoutResId, modeId, width, height);
    }

    public KeyboardWrapper(Context context, int xmlLayoutResId, int modeId) {
        super(context, xmlLayoutResId, modeId);
    }

    public KeyboardWrapper(Context context, int layoutTemplateResId, CharSequence characters, int columns, int horizontalPadding) {
        super(context, layoutTemplateResId, characters, columns, horizontalPadding);
    }

    public static KeyboardWrapper from(Keyboard keyboard, Context context) {
        KeyboardWrapper wrapper = new KeyboardWrapper(context, R.xml.empty_kbd);
        wrapper.mKeyboard = keyboard;

        return wrapper;
    }

    @Override
    public List<Key> getKeys() {
        return mKeyboard.getKeys();
    }

    @Override
    public List<Key> getModifierKeys() {
        return mKeyboard.getModifierKeys();
    }

    // Measured from the real (already scaled) key rectangles, not from the
    // original size multiplied by the factor: per-key rounding could make
    // the last key stick out of the measured width/height by a few pixels,
    // which clipped the rightmost/bottom keys.
    @Override
    public int getHeight() {
        int maxBottom = maxKeyEdge(true);
        return maxBottom > 0 ? maxBottom : (int) Math.ceil(mKeyboard.getHeight() * mHeightFactor);
    }

    @Override
    public int getMinWidth() {
        int maxRight = maxKeyEdge(false);
        return maxRight > 0 ? maxRight : (int) Math.ceil(mKeyboard.getMinWidth() * mWidthFactor);
    }

    private int maxKeyEdge(boolean vertical) {
        int max = 0;
        for (Key key : mKeyboard.getKeys()) {
            if (key == null) {
                continue;
            }
            int edge = vertical ? key.y + key.height : key.x + key.width;
            if (edge > max) {
                max = edge;
            }
        }
        return max;
    }

    @Override
    public boolean setShifted(boolean shiftState) {
        return mKeyboard.setShifted(shiftState);
    }

    @Override
    public boolean isShifted() {
        return mKeyboard.isShifted();
    }

    @Override
    public int getShiftKeyIndex() {
        return mKeyboard.getShiftKeyIndex();
    }

    @Override
    public int[] getNearestKeys(int x, int y) {
        return mKeyboard.getNearestKeys(x, y);
    }

    public void setHeightFactor(float factor) {
        mHeightFactor = factor;
    }

    public void setWidthFactor(float factor) {
        mWidthFactor = factor;
    }

    /**
     * Wrapper fix: {@link LeanbackKeyboardContainer#onModeChangeClick}
     */
    @Override
    public boolean equals(@Nullable Object obj) {
        if (obj instanceof KeyboardWrapper) {
            return mKeyboard.equals(((KeyboardWrapper) obj).mKeyboard);
        }

        if (obj instanceof Keyboard) {
            return mKeyboard.equals(obj);
        }

        return false;
    }

    @Override
    public int hashCode() {
        return mKeyboard != null ? mKeyboard.hashCode() : super.hashCode();
    }
}
