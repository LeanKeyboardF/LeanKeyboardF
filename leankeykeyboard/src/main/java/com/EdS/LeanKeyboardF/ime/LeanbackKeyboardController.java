package com.EdS.LeanKeyboardF.ime;

import android.graphics.PointF;
import android.inputmethodservice.InputMethodService;
import android.inputmethodservice.Keyboard.Key;
import android.os.Handler;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnHoverListener;
import android.view.View.OnLayoutChangeListener;
import android.view.View.OnTouchListener;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.RelativeLayout;
import androidx.annotation.NonNull;
import com.EdS.LeanKeyboardF.ime.LeanbackKeyboardContainer.KeyFocus;
import com.EdS.LeanKeyboardF.ime.pano.util.TouchNavSpaceTracker;
import com.EdS.LeanKeyboardF.utils.LeanKeyPreferences;
import com.EdS.LeanKeyboardF.utils.LeanbackDebugLog;
import com.EdS.LeanKeyboardF.R;

import java.util.ArrayList;

public class LeanbackKeyboardController implements LeanbackKeyboardContainer.VoiceListener,
                                                   LeanbackKeyboardContainer.DismissListener,
                                                   OnTouchListener, OnHoverListener, Runnable {
    public static final int CLICK_MOVEMENT_BLOCK_DURATION_MS = 500;
    private static final boolean DEBUG = false;
    private static final int KEY_CHANGE_HISTORY_SIZE = 10;
    private static final long KEY_CHANGE_REVERT_TIME_MS = 100L;
    private static final String TAG = "LbKbController";
    public static final String TAG_GO = "Go";
    private boolean mClickConsumed;
    private LeanbackKeyboardContainer mContainer;
    private InputMethodService mContext;
    private DoubleClickDetector mDoubleClickDetector;
    private LeanbackKeyboardContainer.KeyFocus mCurrentFocus;
    private Handler mHandler;
    private InputListener mInputListener;
    ArrayList<KeyChange> mKeyChangeHistory;
    private LeanbackKeyboardContainer.KeyFocus mKeyDownKeyFocus;
    private boolean mKeyDownReceived;
    private boolean mLongPressHandled;
    private int mMoveCount;
    private OnLayoutChangeListener mOnLayoutChangeListener;
    public float mResizeSquareDistance;
    private TouchNavSpaceTracker mSpaceTracker;
    private LeanbackKeyboardContainer.KeyFocus mTempFocus;
    private PointF mTempPoint;
    private LeanbackKeyboardController.TouchEventListener mTouchEventListener;
    private long mPrevTime;
    private boolean mShowInput;
    private int mLastEditorIdPhysicalKeyboardWasUsed;
    private boolean mHideKeyboardWhenPhysicalKeyboardUsed = true;
    private boolean mPhysicalAltDown;
    private boolean mPhysicalShiftDown;
    private boolean mPhysicalLangSwitchConsumed;

    public LeanbackKeyboardController(final InputMethodService context,
                                      final InputListener listener) {
        this(context, listener, new TouchNavSpaceTracker(), new LeanbackKeyboardContainer(context));
    }

    public LeanbackKeyboardController(final InputMethodService context,
                                      final InputListener listener,
                                      final TouchNavSpaceTracker tracker,
                                      final LeanbackKeyboardContainer container) {
        mDoubleClickDetector = new DoubleClickDetector();
        mOnLayoutChangeListener = (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            left = right - left;
            top = bottom - top;
            if (left > 0 && top > 0) {
                if (mSpaceTracker != null) {
                    mSpaceTracker.setPixelSize((float) left, (float) top);
                }

                if (left != oldRight - oldLeft || top != oldBottom - oldTop) {
                    initInputView();
                }
            }

        };
        mTouchEventListener = new TouchEventListener();
        mCurrentFocus = new KeyFocus();
        mTempFocus = new KeyFocus();
        mKeyChangeHistory = new ArrayList<>(11);
        mTempPoint = new PointF();
        mKeyDownReceived = false;
        mLongPressHandled = false;
        mContext = context;
        mResizeSquareDistance = context.getResources().getDimension(R.dimen.resize_move_distance);
        mResizeSquareDistance *= mResizeSquareDistance;
        mInputListener = listener;
        setSpaceTracker(tracker);
        setKeyboardContainer(container);
        mContainer.setVoiceListener(this);
        mContainer.setDismissListener(this);
    }

    private boolean applyLETVFixesDown(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                return true;
            default:
                return false;
        }
    }

    private boolean applyLETVFixesUp(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_MENU:
                mContainer.switchToNextKeyboard();
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                fakeKeyIndex(0, KeyFocus.TYPE_ACTION);
                break;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                fakeKeyCode(LeanbackKeyboardView.KEYCODE_DELETE);
                break;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                fakeKeyCode(LeanbackKeyboardView.ASCII_SPACE);
                break;
            default:
                return false;
        }

        return true;
    }

    private void beginLongClickCountdown() {
        this.mClickConsumed = false;
        Handler handler = this.mHandler;
        if (handler == null) {
            handler = new Handler();
            this.mHandler = handler;
        }

        handler.removeCallbacks(this);
        handler.postDelayed(this, (long) 1000);
    }

    private void clearKeyIfNecessary() {
        ++mMoveCount;
        if (mMoveCount >= 3) {
            mMoveCount = 0;
            mKeyDownKeyFocus = null;
        }

    }

    private void commitKey() {
        this.commitKey(this.mContainer.getCurrFocus());
    }

    /**
     * NOTE: Where all magic happens. Input from virtual kbd is processed here.
     * @param focus current key
     */
    private void commitKey(KeyFocus focus) {
        if (mContainer != null && focus != null) {
            switch (focus.type) {
                case KeyFocus.TYPE_VOICE:
                    mContainer.onVoiceClick();
                    return;
                case KeyFocus.TYPE_ACTION: // User presses Go, Send, Search etc
                    mInputListener.onEntry(InputListener.ENTRY_TYPE_ACTION, 0, null);
                    // mContext.hideWindow(); // SmartYouTubeTV fix: force hide keyboard
                    return;
                case KeyFocus.TYPE_CLIPBOARD: // User presses Clear, Select All, Copy, Cut, or Paste
                    mInputListener.onEntry(InputListener.ENTRY_TYPE_CLIPBOARD, focus.index, null);
                    return;
                case KeyFocus.TYPE_SUGGESTION:
                    commitSuggestion(focus.index);
                    return;
                default:
                    Key key = mContainer.getKey(focus.type, focus.index);
                    if (key != null) {
                        // Popup/mini-keyboard keys may carry no codes at all
                        // (icon-only keys); fall back to the label's first
                        // char - the same default AOSP Keyboard.Key applies.
                        int code;
                        if (key.codes != null && key.codes.length > 0) {
                            code = key.codes[0];
                        } else if (key.label != null && key.label.length() > 0) {
                            code = key.label.charAt(0);
                        } else {
                            return;
                        }
                        handleCommitKeyboardKey(code, key.label);
                    }
            }
        }
    }

    // Picks suggestion / clipboard-history item `index`. Used both by the
    // D-pad focus path (commitKey) and by a direct tap on the item.
    private void commitSuggestion(int index) {
        if (mContainer.isShowingClipboardBuffer()) {
            CharSequence fullText = mContainer.getClipboardBufferText(index);
            mInputListener.onEntry(InputListener.ENTRY_TYPE_BUFFER_SUGGESTION, index, fullText);
            mContainer.hideClipboardBuffer();
        } else {
            mInputListener.onEntry(InputListener.ENTRY_TYPE_SUGGESTION, 0, mContainer.getSuggestionText(index));
        }
    }

    private void fakeClickDown() {
        mContainer.setTouchState(LeanbackKeyboardContainer.TOUCH_STATE_CLICK);
    }

    private void fakeKeyCode(final int keyCode) {
        mContainer.getCurrFocus().code = keyCode;
        handleCommitKeyboardKey(keyCode, null);
    }

    /**
     * Fake key index
     * @param index key index
     * @param type {@link KeyFocus KeyFocus} constant
     */
    private void fakeKeyIndex(final int index, final int type) {
        LeanbackKeyboardContainer.KeyFocus focus = mContainer.getCurrFocus();
        focus.index = index;
        focus.type = type;
        commitKey(focus);
    }

    private void fakeLongClickDown() {
        LeanbackKeyboardContainer container = mContainer;
        container.onKeyLongPress();
        container.setTouchState(LeanbackKeyboardContainer.TOUCH_STATE_CLICK);
    }

    private void fakeLongClickUp() {
        this.mContainer.setTouchState(0);
    }

    private PointF getBestSnapPosition(final PointF currPoint, final long currTime) {
        if (mKeyChangeHistory.size() <= 1) {
            return currPoint;
        } else {
            int count = 0;

            PointF pos;
            while (true) {
                pos = currPoint;
                if (count >= mKeyChangeHistory.size() - 1) {
                    break;
                }

                LeanbackKeyboardController.KeyChange change = mKeyChangeHistory.get(count);
                if (currTime - mKeyChangeHistory.get(count + 1).time < KEY_CHANGE_REVERT_TIME_MS) {
                    pos = change.position;
                    mKeyChangeHistory.clear();
                    mKeyChangeHistory.add(new LeanbackKeyboardController.KeyChange(currTime, pos));
                    break;
                }

                ++count;
            }

            return pos;
        }
    }

    private PointF getCurrentKeyPosition() {
        if (mContainer != null) {
            LeanbackKeyboardContainer.KeyFocus focus = mContainer.getCurrFocus();
            return new PointF((float) focus.rect.centerX(), (float) focus.rect.centerY());
        } else {
            return null;
        }
    }

    private PointF getRelativePosition(View view, MotionEvent event) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        float x = event.getRawX();
        float y = event.getRawY();
        return new PointF(x - (float) location[0], y - (float) location[1]);
    }

    private int getSimplifiedKey(final int keyCode) {
        int defaultCode = KeyEvent.KEYCODE_DPAD_CENTER;
        if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER) {
            final byte enter = KeyEvent.KEYCODE_ENTER;
            defaultCode = enter;
            if (keyCode != KeyEvent.KEYCODE_ENTER) {
                defaultCode = enter;
                if (keyCode != KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    defaultCode = keyCode;
                    if (keyCode == KeyEvent.KEYCODE_BUTTON_A) {
                        defaultCode = enter;
                    }
                }
            }
        }
        
        if (defaultCode == KeyEvent.KEYCODE_BUTTON_B) {
            defaultCode = KeyEvent.KEYCODE_BACK;
        }

        return defaultCode;
    }

    /**
     * NOTE: Specials keys (e.g. voice key) handled here
     * @param keyCode key code e.g {@link LeanbackKeyboardView#KEYCODE_SHIFT LeanbackKeyboardView.KEYCODE_SHIFT}
     * @param text typed content
     */
    private void handleCommitKeyboardKey(int keyCode, CharSequence text) {
        switch (keyCode) {
            case LeanbackKeyboardView.KEYCODE_DISMISS_MINI_KEYBOARD:
                mContainer.dismissMiniKeyboard();
                return;
            case LeanbackKeyboardView.KEYCODE_VOICE:
                mContainer.startVoiceRecording();
                return;
            case LeanbackKeyboardView.KEYCODE_CAPS_LOCK:
                mContainer.onShiftDoubleClick(mContainer.isCapsLockOn());
                return;
            case LeanbackKeyboardView.KEYCODE_DELETE:
                mInputListener.onEntry(InputListener.ENTRY_TYPE_BACKSPACE, LeanbackKeyboardView.SHIFT_OFF, null);
                return;
            case LeanbackKeyboardView.KEYCODE_RIGHT:
                mInputListener.onEntry(InputListener.ENTRY_TYPE_RIGHT, LeanbackKeyboardView.SHIFT_OFF, null);
                return;
            case LeanbackKeyboardView.KEYCODE_LEFT:
                mInputListener.onEntry(InputListener.ENTRY_TYPE_LEFT, LeanbackKeyboardView.SHIFT_OFF, null);
                return;
            case LeanbackKeyboardView.KEYCODE_SYM_TOGGLE:
                LeanbackDebugLog.d(mContext, TAG, "mode change");

                mContainer.onModeChangeClick();
                return;
            case LeanbackKeyboardView.KEYCODE_SHIFT:
                LeanbackDebugLog.d(mContext, TAG, "shift");

                mContainer.onShiftClick();
                return;
            case LeanbackKeyboardView.ASCII_SPACE:
                mInputListener.onEntry(InputListener.ENTRY_TYPE_STRING, keyCode, " ");
                mContainer.onSpaceEntry();
                return;
            case LeanbackKeyboardView.ASCII_PERIOD:
                mInputListener.onEntry(InputListener.ENTRY_TYPE_STRING, keyCode, text);
                mContainer.onPeriodEntry();
                return;
            case LeanbackKeyboardView.KEYCODE_LANG_TOGGLE:
                LeanbackDebugLog.d(mContext, TAG, "language change");

                mContainer.onLangKeyClick();
                return;
            case LeanbackKeyboardView.KEYCODE_CLIPBOARD:
                LeanbackDebugLog.d(mContext, TAG, "paste from clipboard");

                mContainer.onClipboardClick(mInputListener);
                return;
            default:
                mInputListener.onEntry(InputListener.ENTRY_TYPE_STRING, keyCode, text);
                mContainer.onTextEntry();
                if (mContainer.isMiniKeyboardOnScreen()) {
                    mContainer.dismissMiniKeyboard();
                }

        }
    }

    private boolean handleKeyDownEvent(int keyCode, int eventRepeatCount) {
        keyCode = getSimplifiedKey(keyCode);
        boolean handled;
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            mContainer.cancelVoiceRecording();
            handled = false;
        } else if (mContainer.isVoiceVisible()) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                mContainer.cancelVoiceRecording();
            }

            handled = true;
        } else {
            handled = true;
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    handled = onDirectionalMove(LeanbackKeyboardContainer.DIRECTION_UP);
                    break;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    handled = onDirectionalMove(LeanbackKeyboardContainer.DIRECTION_DOWN);
                    break;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    handled = onDirectionalMove(LeanbackKeyboardContainer.DIRECTION_LEFT);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    handled = onDirectionalMove(LeanbackKeyboardContainer.DIRECTION_RIGHT);
                    break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (eventRepeatCount == 0) {
                        mMoveCount = 0;
                        mKeyDownKeyFocus = new LeanbackKeyboardContainer.KeyFocus();
                        mKeyDownKeyFocus.set(mContainer.getCurrFocus());
                    } else if (eventRepeatCount == 1 && handleKeyLongPress(keyCode)) { // space long press handler and others
                        mKeyDownKeyFocus = null;
                    }

                    handled = true;
                    if (isKeyHandledOnKeyDown(mContainer.getCurrKeyCode())) {
                        commitKey();
                        handled = true;
                    }
                    break;
                case KeyEvent.KEYCODE_BUTTON_X:
                    handleCommitKeyboardKey(LeanbackKeyboardView.KEYCODE_DELETE, null);
                    handled = true;
                    break;
                case KeyEvent.KEYCODE_BUTTON_Y:
                    handleCommitKeyboardKey(LeanbackKeyboardView.ASCII_SPACE, null);
                    handled = true;
                    break;
                case KeyEvent.KEYCODE_BUTTON_L1:
                    handleCommitKeyboardKey(LeanbackKeyboardView.KEYCODE_LEFT, null);
                    handled = true;
                    break;
                case KeyEvent.KEYCODE_BUTTON_R1:
                    handleCommitKeyboardKey(LeanbackKeyboardView.KEYCODE_RIGHT, null);
                    handled = true;
                case KeyEvent.KEYCODE_BUTTON_THUMBL:
                case KeyEvent.KEYCODE_BUTTON_THUMBR:
                    break;
                default:
                    handled = false;
            }
        }

        if (!handled) {
            handled = applyLETVFixesDown(keyCode);
        }

        return handled;
    }

    private boolean handleKeyLongPress(int keyCode) {
        mLongPressHandled = isEnterKey(keyCode) && mContainer.onKeyLongPress();

        if (mContainer.isMiniKeyboardOnScreen()) {
            LeanbackDebugLog.d(mContext, TAG, "mini keyboard shown after long press");
        }

        return mLongPressHandled;
    }

    private boolean handleKeyUpEvent(int keyCode, long currTime) {
        keyCode = getSimplifiedKey(keyCode);
        boolean handled;

        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            handled = false;
        } else if (mContainer.isVoiceVisible()) {
            handled = true;
        } else {
            handled = true;
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    clearKeyIfNecessary();
                    handled = true;
                    break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (mContainer.getCurrKeyCode() == LeanbackKeyboardView.KEYCODE_SHIFT) {
                        mDoubleClickDetector.addEvent(currTime);
                        handled = true;
                    } else {
                        handled = true;
                        if (!isKeyHandledOnKeyDown(mContainer.getCurrKeyCode())) {
                            commitKey(mKeyDownKeyFocus);
                            handled = true;
                        }
                    }
                case KeyEvent.KEYCODE_BUTTON_X:
                case KeyEvent.KEYCODE_BUTTON_Y:
                case KeyEvent.KEYCODE_BUTTON_L1:
                case KeyEvent.KEYCODE_BUTTON_R1:
                    break;
                case KeyEvent.KEYCODE_BUTTON_THUMBL:
                    handleCommitKeyboardKey(LeanbackKeyboardView.KEYCODE_SYM_TOGGLE, null);
                    handled = true;
                    break;
                case KeyEvent.KEYCODE_BUTTON_THUMBR:
                    handleCommitKeyboardKey(LeanbackKeyboardView.KEYCODE_CAPS_LOCK, null);
                    handled = true;
                    break;
                case KeyEvent.KEYCODE_VOICE_ASSIST:
                case KeyEvent.KEYCODE_SEARCH:
                    mContainer.startVoiceRecording();
                    handled = true;
                    break;
                default:
                    handled = false;
            }
        }

        if (!handled) {
            handled = applyLETVFixesUp(keyCode);
        }

        return handled;
    }

    private void initInputView() {
        mContainer.onInitInputView();
        updatePositionToCurrentFocus();
    }

    /**
     * Simple throttle routine.
     * @param callInterval interval
     * @return is allowed
     */
    private boolean isCallAllowedOrigin(int callInterval) {
        long currTimeMS = System.currentTimeMillis();
        long timeDelta = currTimeMS - mPrevTime;
        if (mPrevTime != 0 && timeDelta <= (callInterval * 3)) {
            if (timeDelta > callInterval) {
                mPrevTime = 0;
                return true;
            }
        } else {
            mPrevTime = currTimeMS;
        }

        return false;
    }

    /**
     * Simple throttle routine. Simplified comparing to previous. Not tested yet!!!!
     * @param interval interval
     * @return is allowed
     */
    private boolean isCallAllowed2(int interval) {
        long currTimeMS = System.currentTimeMillis();
        long timeDelta = currTimeMS - mPrevTime;
        if (mPrevTime == 0) {
            mPrevTime = currTimeMS;
            return true;
        } else if (timeDelta > interval) {
            mPrevTime = 0;
        }

        return false;
    }

    private boolean isEnterKey(int keyCode) {
        keyCode = getSimplifiedKey(keyCode);
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER;
    }

    /**
     * Whether key down is handled
     * @param currKeyCode key code e.g. {@link LeanbackKeyboardView#KEYCODE_DELETE LeanbackKeyboardView.KEYCODE_DELETE}
     * @return key down is handled
     */
    private boolean isKeyHandledOnKeyDown(int currKeyCode) {
        return currKeyCode == LeanbackKeyboardView.KEYCODE_DELETE || currKeyCode == LeanbackKeyboardView.KEYCODE_LEFT || currKeyCode == LeanbackKeyboardView.KEYCODE_RIGHT;
    }

    private void moveSelectorToPoint(float x, float y) {
        LeanbackKeyboardContainer container = mContainer;
        LeanbackKeyboardContainer.KeyFocus focus = mTempFocus;
        container.getBestFocus(x, y, focus);
        mContainer.setFocus(mTempFocus, false);
    }

    private boolean onDirectionalMove(int dir) {
        if (mContainer.getNextFocusInDirection(dir, mCurrentFocus, mTempFocus)) {
            mContainer.updateCyclicFocus(dir, mCurrentFocus, mTempFocus);
            mContainer.setFocus(mTempFocus);
            mCurrentFocus.set(mTempFocus);
            clearKeyIfNecessary();
        }

        return true;
    }

    private void performBestSnap(long time) {
        LeanbackKeyboardContainer.KeyFocus focus = mContainer.getCurrFocus();
        mTempPoint.x = (float) focus.rect.centerX();
        mTempPoint.y = (float) focus.rect.centerY();
        PointF pos = getBestSnapPosition(mTempPoint, time);
        mContainer.getBestFocus(pos.x, pos.y, mTempFocus);
        mContainer.setFocus(mTempFocus);
        updatePositionToCurrentFocus();
    }

    /**
     * Set key state
     * @param keyIndex key index
     * @param keyState constant e.g. {@link LeanbackKeyboardContainer#TOUCH_STATE_CLICK LeanbackKeyboardContainer.TOUCH_STATE_CLICK}
     */
    private void setKeyState(int keyIndex, boolean keyState) {
        LeanbackKeyboardContainer container = this.mContainer;
        LeanbackKeyboardContainer.KeyFocus focus = container.getCurrFocus();
        focus.index = keyIndex;
        focus.type = KeyFocus.TYPE_MAIN;
        byte state;
        if (keyState) {
            state = LeanbackKeyboardContainer.TOUCH_STATE_CLICK;
        } else {
            state = LeanbackKeyboardContainer.TOUCH_STATE_NO_TOUCH;
        }

        container.setTouchState(state);
    }

    private void updatePositionToCurrentFocus() {
        PointF pos = getCurrentKeyPosition();
        if (pos != null && mSpaceTracker != null) {
            mSpaceTracker.setPixelPosition(pos.x, pos.y);
        }

    }

    public boolean areSuggestionsEnabled() {
        return mContainer != null && mContainer.areSuggestionsEnabled();
    }

    public void setSuggestionsEnabled(boolean enabled) {
        if (mContainer != null) {
            mContainer.setSuggestionsEnabled(enabled);
        }
    }

    public boolean enableAutoEnterSpace() {
        return mContainer != null && mContainer.enableAutoEnterSpace();
    }

    public View getView() {
        if (mContainer != null) {
            RelativeLayout view = mContainer.getView();
            view.setClickable(true);
            view.setOnTouchListener(this);
            view.setOnHoverListener(this);
            view.setOnClickListener(v -> commitKey(mContainer.getCurrFocus()));
            Button button = mContainer.getGoButton();
            button.setOnTouchListener(this);
            button.setOnHoverListener(this);
            button.setTag(TAG_GO);
            button.setOnClickListener(v -> fakeKeyIndex(0, KeyFocus.TYPE_ACTION));

            // The 5 clipboard action buttons (Clear/Select All/Copy/Cut/Paste)
            // are plain clickable ImageButtons: a direct tap is consumed by
            // the button itself and never reaches the coordinate-based
            // getBestFocus() hit-testing above (that logic still runs the
            // D-pad/remote-navigation case). Give each one a real click
            // listener so a touch always triggers the right action,
            // regardless of exact pixel alignment with the keyboard rows.
            for (int i = 0; i < mContainer.getClipboardButtonCount(); i++) {
                final int index = i;
                View clipboardButton = mContainer.getClipboardButton(index);
                if (clipboardButton != null) {
                    clipboardButton.setOnClickListener(v ->
                            mInputListener.onEntry(InputListener.ENTRY_TYPE_CLIPBOARD, index, null));
                }
            }

            return view;
        } else {
            return null;
        }
    }

    public void onDismiss(boolean fromVoice) {
        if (fromVoice) {
            mInputListener.onEntry(InputListener.ENTRY_TYPE_VOICE_DISMISS, LeanbackKeyboardView.SHIFT_OFF, null);
        } else {
            mInputListener.onEntry(InputListener.ENTRY_TYPE_DISMISS, LeanbackKeyboardView.SHIFT_OFF, null);
        }
    }
    
    public boolean onGenericMotionEvent(MotionEvent event) {
        return mSpaceTracker != null && mContext != null && mContext.isInputViewShown() && mSpaceTracker.onGenericMotionEvent(event);
    }

    /**
     * Control keyboard from the mouse. Movement catching
     * @param view active view
     * @param event event object
     * @return is hover handled
     */
    @Override
    public boolean onHover(View view, MotionEvent event) {
        boolean handled = false;
        if (event.getAction() == MotionEvent.ACTION_HOVER_MOVE) {
            PointF pos = getRelativePosition(mContainer.getView(), event);
            moveSelectorToPoint(pos.x, pos.y);
            handled = true;
        }

        return handled;
    }

    /**
     * True if this key event should be treated as ordinary physical-keyboard
     * input and passed straight through to the system/InputConnection,
     * bypassing this controller's own D-pad-oriented key handling entirely.
     *
     * A real hardware Enter key must behave like a normal newline/submit
     * key press. Internally, isEnterKey()/getSimplifiedKey() deliberately
     * treat KEYCODE_ENTER (and KEYCODE_NUMPAD_ENTER) the same as
     * KEYCODE_DPAD_CENTER, because on a remote control "OK" is sometimes
     * reported as one and sometimes the other - but that also means a
     * genuine Enter key on an attached hardware keyboard would otherwise
     * "commit whatever on-screen key currently has focus" instead of
     * inserting a newline / triggering the field's IME action.
     */
    public boolean isPhysicalPassthroughKey(int keyCode, @NonNull KeyEvent event) {
        return isPhysicalKeyboardModeEnabled()
                && isPhysicalKeyboardEvent(event)
                && (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER);
    }

    /**
     * Handles Alt/Shift tracking for a real hardware keyboard, independent of
     * whether the on-screen keyboard view is currently shown.
     *
     * IMPORTANT: this must be called from the IME service *before* the
     * isInputViewShown()-gated onKeyDown() above, and regardless of its
     * result. Physical typing hides the on-screen keyboard window (see
     * onPhysicalKeyboardKeyPressed()), and once hidden, isInputViewShown()
     * is false, so LeanbackImeService's "isInputViewShown() && ..." check
     * would short-circuit and never call onKeyDown() again for the rest of
     * the typing session - silently breaking the Alt+Shift combo after the
     * very first physical keystroke if it were handled only there.
     *
     * @return true if the key was consumed here (was Alt or Shift)
     */
    public boolean onPhysicalKeyDown(int keyCode, @NonNull KeyEvent event) {
        // Diagnostic: if Alt+Shift "does nothing" on a given box, turn on
        // Settings -> Misc -> Advanced -> "Debug logging" and check logcat for this
        // line first (see README "Debug logging" for the exact command).
        // treatedAsPhysical=false here means isPhysicalKeyboardEvent()
        // rejected the event outright (neither deviceId>0 nor a
        // SOURCE_KEYBOARD source flag matched) - this event never reaches
        // trackPhysicalModifierDown() below at all. If the line never
        // appears even while holding the keys, the OS itself is very
        // likely intercepting Alt+Shift as a global "switch keyboard
        // layout" shortcut before it ever reaches this IME.
        LeanbackDebugLog.d(mContext, TAG, "onPhysicalKeyDown keyCode=" + keyCode
                + " deviceId=" + event.getDeviceId()
                + " source=" + event.getSource()
                + " physicalModeEnabled=" + isPhysicalKeyboardModeEnabled()
                + " treatedAsPhysical=" + isPhysicalKeyboardEvent(event));

        if (isPhysicalKeyboardModeEnabled() && isPhysicalKeyboardEvent(event)) {
            if (trackPhysicalModifierDown(keyCode)) {
                // Alt+Shift together on a real hardware keyboard - switch to the next
                // enabled keyboard language, the same as tapping the on-screen language key.
                if (mPhysicalAltDown && mPhysicalShiftDown && !mPhysicalLangSwitchConsumed) {
                    mPhysicalLangSwitchConsumed = true;
                    // Alt+Shift is a common OS-level "switch keyboard layout"
                    // shortcut, so it's easy to press out of habit. With only
                    // one keyboard enabled, switchToNextKeyboard() would open
                    // the language-picker screen and close the IME - avoid
                    // that surprise when there is nothing to actually switch to.
                    if (mContainer.hasMultipleKeyboards()) {
                        mContainer.switchToNextKeyboard();
                    }
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Counterpart of {@link #onPhysicalKeyDown(int, KeyEvent)} - see that
     * method for why this must be called unconditionally as well.
     *
     * @return true if the key was consumed here (was Alt or Shift)
     */
    public boolean onPhysicalKeyUp(int keyCode, @NonNull KeyEvent event) {
        if (isPhysicalKeyboardModeEnabled() && isPhysicalKeyboardEvent(event)) {
            return trackPhysicalModifierUp(keyCode);
        }
        return false;
    }

    /**
     * Try to handle key down event
     * @param keyCode key code e.g. {@link KeyEvent#KEYCODE_ENTER KeyEvent.KEYCODE_ENTER}
     * @param event {@link KeyEvent KeyEvent}
     * @return is event handled
     */
    public boolean onKeyDown(int keyCode, @NonNull KeyEvent event) {
        //greater than zero means it is a physical keyboard.
        //we also want to hide the view if it's a glyph (for example, not physical volume-up key)
        //if (event.getDeviceId() > 0 && event.isPrintingKey()) onPhysicalKeyboardKeyPressed();
        if (event.isPrintingKey()) onPhysicalKeyboardKeyPressed();

        mCurrentFocus.set(mContainer.getCurrFocus());
        if (mSpaceTracker != null && mSpaceTracker.onKeyDown(keyCode, event)) {
            return true;
        } else {
            if (isEnterKey(keyCode)) {
                mKeyDownReceived = true;
                if (event.getRepeatCount() == 0) {
                    mContainer.setTouchState(LeanbackKeyboardContainer.TOUCH_STATE_CLICK);
                }
            }

            return handleKeyDownEvent(keyCode, event.getRepeatCount());
        }
    }

    private void onPhysicalKeyboardKeyPressed() {
        EditorInfo editorInfo = mContext.getCurrentInputEditorInfo();
        mLastEditorIdPhysicalKeyboardWasUsed = editorInfo == null ? 0 : editorInfo.fieldId;
        if (mHideKeyboardWhenPhysicalKeyboardUsed) {
            mContext.hideWindow();
        }

        // For all other keys, if we want to do transformations on
        // text being entered with a hard keyboard, we need to process
        // it and do the appropriate action.
        // using physical keyboard is more annoying with candidate view in
        // the way
        // so we disable it.

        // stopping any soft-keyboard prediction
        //abortCorrectionAndResetPredictionState(false);
    }

    private boolean isPhysicalKeyboardModeEnabled() {
        return LeanKeyPreferences.instance(mContext).isPhysicalKeyboardMode();
    }

    // A real, connected hardware keyboard is supposed to report a positive
    // device id, with 0/-1 reserved for synthetic events (e.g. the
    // on-screen keyboard's own injected key events) - but some Android TV
    // boxes/remotes don't follow that: their whole input stack (D-pad AND
    // an attached hardware keyboard alike) reports every event with
    // deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD (-1), which made the
    // deviceId-only check below never match anything on that hardware and
    // silently disabled physical-keyboard mode entirely (confirmed via the
    // "Debug logging" adb logcat trace - see onPhysicalKeyDown below).
    // Fall back to the event's source flags in that case: a genuine
    // keyboard-class input device reports InputDevice.SOURCE_KEYBOARD
    // regardless of what deviceId it's (mis)reporting, so it's a more
    // reliable signal on this kind of hardware. This can't misfire on
    // ordinary D-pad/remote navigation (DPAD_UP/DOWN/LEFT/RIGHT/CENTER):
    // those share the same source on such remotes, but
    // trackPhysicalModifierDown()/isPhysicalPassthroughKey() only ever
    // act on Alt/Shift/Enter keycodes, so every other keycode still falls
    // straight through unchanged.
    private boolean isPhysicalKeyboardEvent(@NonNull KeyEvent event) {
        if (event.getDeviceId() > 0) {
            return true;
        }

        return (event.getSource() & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD;
    }

    /**
     * Updates the tracked Alt/Shift state for a hardware key-down event.
     * @return true if the key was Alt or Shift (and was therefore handled here)
     */
    private boolean trackPhysicalModifierDown(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT:
                mPhysicalAltDown = true;
                return true;
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
                mPhysicalShiftDown = true;
                return true;
            default:
                return false;
        }
    }

    /**
     * Updates the tracked Alt/Shift state for a hardware key-up event.
     * @return true if the key was Alt or Shift (and was therefore handled here)
     */
    private boolean trackPhysicalModifierUp(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT:
                mPhysicalAltDown = false;
                mPhysicalLangSwitchConsumed = false;
                return true;
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
                mPhysicalShiftDown = false;
                mPhysicalLangSwitchConsumed = false;
                return true;
            default:
                return false;
        }
    }

    public boolean onKeyUp(int keyCode, KeyEvent keyEvent) {
        if (mSpaceTracker != null && mSpaceTracker.onKeyUp(keyCode, keyEvent)) {
            return true;
        } else {
            if (isEnterKey(keyCode)) {
                if (!mKeyDownReceived || mLongPressHandled) {
                    mLongPressHandled = false;
                    return true;
                }

                mKeyDownReceived = false;
                if (mContainer.getTouchState() == 3) {
                    mContainer.setTouchState(1);
                }
            }

            return handleKeyUpEvent(keyCode, keyEvent.getEventTime());
        }
    }

    // "Move" mode of the floating keyboard: while it is on, the remote's
    // arrow keys move the keyboard instead of the focus (the keys are
    // intercepted in LeanbackImeService before they get here).
    private boolean mMoveMode;

    public boolean isMoveMode() {
        return mMoveMode;
    }

    public void setMoveMode(boolean active) {
        mMoveMode = active;

        if (mContainer != null) {
            mContainer.setMoveButtonActive(active);
        }
    }

    public void onStartInput(EditorInfo info) {
        if (mContainer != null) {
            mContainer.onStartInput(info);
            initInputView();
        }

        //// prevent accidental kbd pop-up on FireTV devices
        //// more info: https://forum.xda-developers.com/fire-tv/general/guide-change-screen-keyboard-to-leankey-t3527675/page2
        //int maskAction = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        //mShowInput = maskAction != 0;

        mShowInput = info != null && info.inputType != InputType.TYPE_NULL;
    }

    public boolean showInputView() {
        return mShowInput;
    }

    private void onHideIme() {
        mContext.requestHideSelf(InputMethodManager.HIDE_NOT_ALWAYS);
    }

    public void onStartInputView() {
        mKeyDownReceived = false;

        if (mContainer != null) {
            mContainer.onStartInputView();
        }

        mDoubleClickDetector.reset();
    }

    @Override
    public boolean onTouch(View view, MotionEvent event) {
        Object tag = view.getTag();
        boolean isEnterKey = TAG_GO.equals(tag);
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (isEnterKey) {
                    break;
                }

                if (mContainer.isVoiceVisible()) {
                    // Voice overlay is up. Do not hit-test the hidden keys under
                    // the finger: a tap there used to type a hidden letter.
                    break;
                }

                moveSelectorToPoint(event.getX(), event.getY());
                fakeClickDown();
                beginLongClickCountdown();
                break;
            case MotionEvent.ACTION_UP:
                if (mHandler != null) {
                    mHandler.removeCallbacks(this);
                }

                if (isEnterKey) {
                    view.performClick();
                    break;
                }

                if (mContainer.isVoiceVisible()) {
                    // Same as OK / Right with a remote: a tap cancels voice input.
                    mClickConsumed = true;
                    mContainer.cancelVoiceRecording();
                    break;
                }

                if (!mClickConsumed) {
                    mClickConsumed = true;
                    // A tap always commits the focused key; only the long-press
                    // countdown above opens the popup. The old double-tap check
                    // was based on time only, so typing any two characters in
                    // under 300 ms (like "ll" or "12") opened a popup instead
                    // of typing the second character.
                    view.performClick();
                }

                fakeLongClickUp();
                break;
            case MotionEvent.ACTION_CANCEL:
                // The gesture was taken over (e.g. dragging the floating
                // keyboard in move mode): do not click and do not let the
                // long-press countdown open a popup after the touch ended.
                if (mHandler != null) {
                    mHandler.removeCallbacks(this);
                }
                mClickConsumed = true;
                fakeLongClickUp();
                break;
            default:
                return false;
        }

        return true;
    }

    @Override
    public void onVoiceResult(String result) {
        // Close the voice overlay for every voice source. The fallback
        // RecognizerIntent path does not go through MyVoiceRecognitionListener
        // (whose onResults closes it), so the overlay used to stay up.
        mContainer.cancelVoiceRecording();
        mInputListener.onEntry(InputListener.ENTRY_TYPE_VOICE, 0, result);
    }

    public void stopVoiceRecognition() {
        if (mContainer != null) {
            mContainer.stopVoiceRecognition();
        }
    }

    @Override
    public void run() {
        if (!mClickConsumed) {
            mClickConsumed = true;
            fakeLongClickDown();
        }
    }

    public void setKeyboardContainer(LeanbackKeyboardContainer container) {
        mContainer = container;
        container.setSuggestionClickListener(this::commitSuggestion);
        container.getView().addOnLayoutChangeListener(mOnLayoutChangeListener);
    }

    public void setSpaceTracker(TouchNavSpaceTracker tracker) {
        mSpaceTracker = tracker;
        tracker.setLPFEnabled(true);
        tracker.setKeyEventListener(mTouchEventListener);
    }

    public void onDestroy() {
        if (mHandler != null) {
            mHandler.removeCallbacks(this);
        }

        if (mContainer != null) {
            mContainer.destroy();
        }
    }

    public void initKeyboards() {
        mContainer.initKeyboards();
    }

    public void updateSuggestions(ArrayList<String> suggestions) {
        if (mContainer != null) {
            mContainer.updateSuggestions(suggestions);
        }

    }

    public void updateSuggestionsRaw(ArrayList<String> suggestions) {
        if (mContainer != null) {
            mContainer.updateSuggestionsRaw(suggestions);
        }

    }

    public void setHideWhenPhysicalKeyboardUsed(boolean hide) {
        mHideKeyboardWhenPhysicalKeyboardUsed = hide;
    }

    private class DoubleClickDetector {
        final long DOUBLE_CLICK_TIMEOUT_MS;
        boolean mFirstClickShiftLocked;
        long mFirstClickTime;

        private DoubleClickDetector() {
            DOUBLE_CLICK_TIMEOUT_MS = 200L;
            mFirstClickTime = 0L;
        }

        public void addEvent(long currTime) {
            if (currTime - mFirstClickTime > DOUBLE_CLICK_TIMEOUT_MS) {
                mFirstClickTime = currTime;
                mFirstClickShiftLocked = mContainer.isCapsLockOn();
                commitKey();
            } else {
                mContainer.onShiftDoubleClick(mFirstClickShiftLocked);
                reset();
            }
        }

        public void reset() {
            mFirstClickTime = 0L;
        }
    }

    public interface InputListener {
        int ENTRY_TYPE_ACTION = 5;
        int ENTRY_TYPE_BACKSPACE = 1;
        int ENTRY_TYPE_BUFFER_SUGGESTION = 10;
        int ENTRY_TYPE_CLIPBOARD = 9;
        int ENTRY_TYPE_DISMISS = 7;
        int ENTRY_TYPE_LEFT = 3;
        int ENTRY_TYPE_RIGHT = 4;
        int ENTRY_TYPE_STRING = 0;
        int ENTRY_TYPE_SUGGESTION = 2;
        int ENTRY_TYPE_VOICE = 6;
        int ENTRY_TYPE_VOICE_DISMISS = 8;

        /**
         * User has typed something
         * @param type type e.g. {@link InputListener#ENTRY_TYPE_ACTION InputListener.ENTRY_TYPE_ACTION}
         * @param keyCode key code e.g. {@link LeanbackKeyboardView#SHIFT_ON LeanbackKeyboardView.SHIFT_ON}
         * @param text text
         */
        void onEntry(int type, int keyCode, CharSequence text);
    }

    private static final class KeyChange {
        public PointF position;
        public long time;

        public KeyChange(long time, PointF position) {
            this.time = time;
            this.position = position;
        }
    }

    private class TouchEventListener implements TouchNavSpaceTracker.KeyEventListener {
        private TouchEventListener() {
        }

        public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (isEnterKey(keyCode)) {
                mKeyDownReceived = true;
                if (event.getRepeatCount() == 0) {
                    mContainer.setTouchState(LeanbackKeyboardContainer.TOUCH_STATE_CLICK);
                    mSpaceTracker.blockMovementUntil(event.getEventTime() + CLICK_MOVEMENT_BLOCK_DURATION_MS);
                    performBestSnap(event.getEventTime());
                }
            }

            return handleKeyDownEvent(keyCode, event.getRepeatCount());
        }

        public boolean onKeyLongPress(int keyCode, KeyEvent event) {
            return handleKeyLongPress(keyCode);
        }

        public boolean onKeyUp(int keyCode, KeyEvent event) {
            if (isEnterKey(keyCode)) {
                if (!mKeyDownReceived || mLongPressHandled) {
                    mLongPressHandled = false;
                    return true;
                }

                mKeyDownReceived = false;
                if (mContainer.getTouchState() == LeanbackKeyboardContainer.TOUCH_STATE_CLICK) {
                    mContainer.setTouchState(LeanbackKeyboardContainer.TOUCH_STATE_TOUCH_SNAP);
                    mSpaceTracker.unblockMovement();
                }
            }

            return handleKeyUpEvent(keyCode, event.getEventTime());
        }
    }
}
