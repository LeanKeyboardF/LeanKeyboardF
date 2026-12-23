package com.EdS.LeanKeyboardF.ime;

import android.animation.Animator;
import android.animation.Animator.AnimatorListener;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.inputmethodservice.Keyboard;
import android.inputmethodservice.Keyboard.Key;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.Animation;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.Transformation;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.RelativeLayout.LayoutParams;
import androidx.core.content.ContextCompat;
import com.EdS.LeanKeyboardF.addons.keyboards.KeyboardManager.KeyboardData;
import com.EdS.LeanKeyboardF.addons.theme.ThemeManager;
import com.EdS.LeanKeyboardF.addons.voice.RecognizerIntentWrapper;
import com.EdS.LeanKeyboardF.helpers.PermissionHelpers;
import com.EdS.LeanKeyboardF.activity.PermissionsActivity;
import com.EdS.LeanKeyboardF.ime.LeanbackKeyboardController.InputListener;
import com.EdS.LeanKeyboardF.ime.voice.RecognizerView;
import com.EdS.LeanKeyboardF.ime.voice.SpeechLevelSource;
import com.EdS.LeanKeyboardF.activity.settings.KbLayoutActivity;
import com.EdS.LeanKeyboardF.activity.settings.KbSettingsActivity;
import com.EdS.LeanKeyboardF.addons.keyboards.KeyboardManager;
import com.EdS.LeanKeyboardF.helpers.Helpers;
import com.EdS.LeanKeyboardF.helpers.MessageHelpers;
import com.EdS.LeanKeyboardF.utils.LeanKeyPreferences;
import com.EdS.LeanKeyboardF.utils.SystemClipboard;
import com.EdS.LeanKeyboardF.utils.LegacyCompat;
import com.EdS.LeanKeyboardF.utils.LeanbackDebugLog;
import com.EdS.LeanKeyboardF.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LeanbackKeyboardContainer {
    private static final boolean DEBUG = false;
    public static final double DIRECTION_STEP_MULTIPLIER = 1.25D;
    private static final String IME_PRIVATE_OPTIONS_ESCAPE_NORTH = "EscapeNorth=1";
    private static final String IME_PRIVATE_OPTIONS_VOICE_DISMISS = "VoiceDismiss=1";
    private static final long MOVEMENT_ANIMATION_DURATION = 150L;
    private static final int MSG_START_INPUT_VIEW = 0;
    protected static final float PHYSICAL_HEIGHT_CM = 5.0F;
    protected static final float PHYSICAL_WIDTH_CM = 12.0F;
    private static final String TAG = "LbKbContainer";
    public static final double TOUCH_MOVE_MIN_DISTANCE = 0.1D;
    public static final int TOUCH_STATE_CLICK = 3;
    public static final int TOUCH_STATE_NO_TOUCH = 0;
    public static final int TOUCH_STATE_TOUCH_MOVE = 2;
    public static final int TOUCH_STATE_TOUCH_SNAP = 1;
    private static final boolean VOICE_SUPPORTED = true;
    public static final Interpolator sMovementInterpolator = new DecelerateInterpolator(1.5F);
    public static final int DIRECTION_UP = 8;
    public static final int DIRECTION_DOWN = 2;
    public static final int DIRECTION_LEFT = 1;
    public static final int DIRECTION_RIGHT = 4;
    private Keyboard mAbcKeyboard;
    private Button mActionButtonView;
    private View mClipboardContainer;
    private View[] mClipboardButtons = new View[5];
    // Only present in the floating layouts (null otherwise).
    private View mMoveButton;
    // Vertical center (screen coordinates) of the keyboard row the user is moving along. Remembered so that
    // going through the Enter button / clipboard column and wrapping around returns to the SAME row.
    private int mRowAnchorY = Integer.MIN_VALUE;
    private boolean mShowingClipboardBuffer = false;
    private final float mAlphaIn;
    private final float mAlphaOut;
    private boolean mAutoEnterSpaceEnabled;
    private boolean mCapCharacters;
    private boolean mCapSentences;
    private boolean mCapWords;
    private final int mClickAnimDur;
    private LeanbackImeService mContext;
    private KeyFocus mCurrKeyInfo = new KeyFocus();
    private DismissListener mDismissListener;
    private KeyFocus mDownKeyInfo = new KeyFocus();
    private CharSequence mEnterKeyText;
    private int mEnterKeyTextResId;
    private boolean mEscapeNorthEnabled;
    private Keyboard mInitialMainKeyboard;
    private KeyboardManager mKeyboardManager;
    private View mKeyboardsContainer;
    private LeanbackKeyboardView mMainKeyboardView;
    private int mMiniKbKeyIndex;
    private Keyboard mNumKeyboard;
    // Field-specific keyboard (number/datetime/email) shown by the adaptive
    // keyboard setting, and which kind of field is active right now.
    private Keyboard mAdaptiveKeyboard;
    private int mAdaptiveKeyboardResId;
    private int mFieldMode = LeanbackUtils.FIELD_MODE_TEXT;
    private float mOverestimate;
    private PointF mPhysicalSelectPos = new PointF(2.0F, 0.5F);
    private PointF mPhysicalTouchPos = new PointF(2.0F, 0.5F);
    private LeanbackKeyboardView mPrevView;
    private Intent mRecognizerIntent;
    private Rect mRect = new Rect();
    private RelativeLayout mRootView;
    private View mSelector;
    private ImageView mKeySelector;
    private Drawable mKeySelectorSquare;
    private Drawable mKeySelectorStretched;
    private ThemeManager mThemeManager;
    private ScaleAnimation mSelectorAnimation;
    private ValueAnimator mSelectorAnimator;
    private SpeechLevelSource mSpeechLevelSource;
    private SpeechRecognizer mSpeechRecognizer;
    private RecognizerIntentWrapper mRecognizerIntentWrapper;
    // Set by the controller: a direct tap on a suggestion (or clipboard
    // history) button must pick that item.
    private SuggestionClickListener mSuggestionClickListener;
    private LinearLayout mSuggestions;
    private View mSuggestionsBg;
    private HorizontalScrollView mSuggestionsContainer;
    private boolean mSuggestionsEnabled;
    private boolean mForceDisableSuggestions;
    private Keyboard mSymKeyboard;
    private KeyFocus mTempKeyInfo = new KeyFocus();
    private PointF mTempPoint = new PointF();
    private boolean mTouchDown = false;
    private int mTouchState = TOUCH_STATE_NO_TOUCH;
    private final int mVoiceAnimDur;
    private final VoiceIntroAnimator mVoiceAnimator;
    private RecognizerView mVoiceButtonView;
    private boolean mVoiceEnabled;
    private boolean mVoiceKeyDismissesEnabled;
    private VoiceListener mVoiceListener;
    private Float mX;
    private Float mY;
    private String mLabel;

    private AnimatorListener mVoiceEnterListener = new AnimatorListener() {
        @Override
        public void onAnimationCancel(Animator animation) {
        }

        @Override
        public void onAnimationEnd(Animator animation) {
        }

        @Override
        public void onAnimationRepeat(Animator animation) {
        }

        @Override
        public void onAnimationStart(Animator animation) {
            mSelector.setVisibility(View.INVISIBLE);
            startRecognition(mContext);
        }
    };

    private AnimatorListener mVoiceExitListener = new AnimatorListener() {
        @Override
        public void onAnimationCancel(Animator animation) {
        }

        @Override
        public void onAnimationEnd(Animator animation) {
            mSelector.setVisibility(View.VISIBLE);
        }

        @Override
        public void onAnimationRepeat(Animator animation) {
        }

        @Override
        public void onAnimationStart(Animator animation) {
            mVoiceButtonView.showNotListening();
            // The container may already have been destroyed (view rebuilt
            // while the voice overlay was closing), which sets this to null.
            if (mSpeechRecognizer != null) {
                mSpeechRecognizer.cancel();
                mSpeechRecognizer.setRecognitionListener(null);
            }
        }
    };

    public LeanbackKeyboardContainer(Context context) {
        mContext = (LeanbackImeService) context;
        final Resources res = mContext.getResources();
        mVoiceAnimDur = res.getInteger(R.integer.voice_anim_duration);
        mAlphaIn = res.getFraction(R.fraction.alpha_in, 1, 1);
        mAlphaOut = res.getFraction(R.fraction.alpha_out, 1, 1);
        mVoiceAnimator = new LeanbackKeyboardContainer.VoiceIntroAnimator(mVoiceEnterListener, mVoiceExitListener);
        // "Floating keyboard" (Misc settings): a compact panel that hugs its
        // content instead of stretching the full screen width.
        final boolean isFloating = LeanKeyPreferences.instance(mContext).isFloatingKeyboard();
        // "Legacy Android mode" (Settings -> Misc -> Advanced): same
        // layouts, but without the two things Android 4 cannot inflate -
        // vector drawables and ?android:attr/selectableItemBackgroundBorderless
        // (both API 21). See LegacyCompat.
        final boolean legacyCompat = LegacyCompat.useCompatLayouts(mContext);
        final int rootLayoutRes;
        if (legacyCompat) {
            rootLayoutRes = isFloating ? R.layout.root_leanback_floating_compat : R.layout.root_leanback_compat;
        } else {
            rootLayoutRes = isFloating ? R.layout.root_leanback_floating : R.layout.root_leanback;
        }
        mRootView = (RelativeLayout) mContext.getLayoutInflater().inflate(rootLayoutRes, null);
        // inflate(id, null) has no parent to resolve the root tag's
        // android:layout_width/height/gravity against, so those XML
        // attributes are silently dropped. The view's real size/position
        // comes from whatever LayoutParams it holds when the system later
        // adds it to its own container (InputMethodService's mInputFrame,
        // a FrameLayout) - which defaults to MATCH_PARENT x MATCH_PARENT
        // if we don't set one explicitly here, overriding our "floating"
        // wrap_content layout no matter what the XML says.
        FrameLayout.LayoutParams rootParams = isFloating
                ? new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)
                : new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM);
        // NOTE: InputMethodService#setInputView() adds the view with its own
        // MATCH_PARENT x WRAP_CONTENT params, so these are not what finally
        // counts. Anything that really must hold for the floating panel (the
        // gap below it) is done by the wrapper that LeanbackImeService puts
        // around the root view, not here.
        mRootView.setLayoutParams(rootParams);
        mKeyboardsContainer = mRootView.findViewById(R.id.keyboard);
        mSuggestionsBg = mRootView.findViewById(R.id.candidate_background);
        mSuggestionsContainer = (HorizontalScrollView) mRootView.findViewById(R.id.suggestions_container);
        mSuggestions = (LinearLayout) mSuggestionsContainer.findViewById(R.id.suggestions);
        mMainKeyboardView = (LeanbackKeyboardView) mRootView.findViewById(R.id.main_keyboard);
        mVoiceButtonView = (RecognizerView) mRootView.findViewById(R.id.voice);
        mActionButtonView = (Button) mRootView.findViewById(R.id.enter);
        mClipboardContainer = mRootView.findViewById(R.id.action_buttons);
        // The floating layouts have a 6th button, "Move" - it is simply the
        // last entry of the row, so focus navigation, the selector and touch
        // handling treat it like the five clipboard buttons.
        mMoveButton = mRootView.findViewById(R.id.action_move);
        mClipboardButtons = new View[mMoveButton != null ? 6 : 5];
        mClipboardButtons[0] = mRootView.findViewById(R.id.action_clear);
        mClipboardButtons[1] = mRootView.findViewById(R.id.action_select_all);
        mClipboardButtons[2] = mRootView.findViewById(R.id.action_copy);
        mClipboardButtons[3] = mRootView.findViewById(R.id.action_cut);
        mClipboardButtons[4] = mRootView.findViewById(R.id.action_paste);
        if (mMoveButton != null) {
            mClipboardButtons[5] = mMoveButton;
        }
        mSelector = mRootView.findViewById(R.id.selector);
        mKeySelector = mRootView.findViewById(R.id.key_selector);
        mKeySelectorSquare = ContextCompat.getDrawable(mContext, R.drawable.key_selector_square);
        mKeySelectorStretched = ContextCompat.getDrawable(mContext, R.drawable.key_selector);
        mThemeManager = new ThemeManager(mContext, mRootView);
        mSelectorAnimation = new ScaleAnimation((FrameLayout) mSelector);
        mOverestimate = mContext.getResources().getFraction(R.fraction.focused_scale, 1, 1);
        final float scale = context.getResources().getFraction(R.fraction.clicked_scale, 1, 1);
        mClickAnimDur = context.getResources().getInteger(R.integer.clicked_anim_duration);
        mSelectorAnimator = ValueAnimator.ofFloat(1.0F, scale);
        mSelectorAnimator.setDuration(mClickAnimDur);
        mSelectorAnimator.addUpdateListener(animation -> {
            final float value = (Float) animation.getAnimatedValue();
            mSelector.setScaleX(value);
            mSelector.setScaleY(value);
        });
        mSpeechLevelSource = new SpeechLevelSource();
        mVoiceButtonView.setSpeechLevelSource(mSpeechLevelSource);
        mSpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(mContext);
        mRecognizerIntentWrapper = new RecognizerIntentWrapper(mContext);
        mVoiceButtonView.setCallback(new RecognizerView.Callback() {
            @Override
            public void onCancelRecordingClicked() {
                cancelVoiceRecording();
            }

            @Override
            public void onStartRecordingClicked() {
                startVoiceRecording();
            }

            @Override
            public void onStopRecordingClicked() {
                cancelVoiceRecording();
            }
        });
        mKeyboardManager = new KeyboardManager(mContext);
        initKeyboards();
    }

    private void configureFocus(KeyFocus focus, Rect rect, int index, int type) {
        focus.type = type;
        focus.index = index;
        focus.rect.set(rect);
    }

    /**
     * NOTE: Initialize {@link KeyFocus} with values
     * @param focus {@link KeyFocus} to configure
     * @param rect {@link Rect}
     * @param index key index
     * @param key {@link Key}
     * @param type {@link KeyFocus#type} constant
     */
    private void configureFocus(KeyFocus focus, Rect rect, int index, Key key, int type) {
        focus.type = type;
        if (key != null) {
            if (key.codes != null && key.codes.length > 0) {
                focus.code = key.codes[0];
            } else {
                focus.code = 0;
            }

            focus.index = index;
            focus.label = key.label;
            focus.rect.left = key.x + rect.left;
            focus.rect.top = key.y + rect.top;
            focus.rect.right = focus.rect.left + key.width;
            focus.rect.bottom = focus.rect.top + key.height;
        } else {
            // A null key means the index was stale (e.g. focus restored
            // across a keyboard switch). Mark the focus invalid instead of
            // leaving the previous key's index/rect/label attached to the
            // new type - downstream code would act on a phantom key.
            focus.index = -1;
            focus.code = 0;
            focus.label = null;
        }
    }

    private void escapeNorth() {
        mDismissListener.onDismiss(false);
    }

    private PointF getAlignmentPosition(final float posXCm, final float posYCm, final PointF result) {
        final float width = (float) (mRootView.getWidth() - mRootView.getPaddingRight() - mRootView.getPaddingLeft());
        final float height = (float) (mRootView.getHeight() - mRootView.getPaddingTop() - mRootView.getPaddingBottom());
        final float size = mContext.getResources().getDimension(R.dimen.selector_size);
        result.x = posXCm / PHYSICAL_WIDTH_CM * (width - size) + (float) mRootView.getPaddingLeft();
        result.y = posYCm / PHYSICAL_HEIGHT_CM * (height - size) + (float) mRootView.getPaddingTop();
        return result;
    }

    private void getPhysicalPosition(final float x, final float y, final PointF position) {
        float width = (float) (mSelector.getWidth() / 2);
        float height = (float) (mSelector.getHeight() / 2);
        float posXCm = (float) (mRootView.getWidth() - mRootView.getPaddingRight() - mRootView.getPaddingLeft());
        float posYCm = (float) (mRootView.getHeight() - mRootView.getPaddingTop() - mRootView.getPaddingBottom());
        float size = mContext.getResources().getDimension(R.dimen.selector_size);
        float availableWidth = posXCm - size;
        float availableHeight = posYCm - size;
        position.x = availableWidth > 0f
                ? (x - width - (float) mRootView.getPaddingLeft()) * PHYSICAL_WIDTH_CM / availableWidth
                : 0f;
        position.y = availableHeight > 0f
                ? (y - height - (float) mRootView.getPaddingTop()) * PHYSICAL_HEIGHT_CM / availableHeight
                : 0f;
    }

    private PointF getTouchSnapPosition() {
        PointF position = new PointF();
        getPhysicalPosition((float) mCurrKeyInfo.rect.centerX(), (float) mCurrKeyInfo.rect.centerY(), position);
        return position;
    }

    public void initKeyboards() {
        updateAddonKeyboard();
    }

    private boolean isMatch(Locale var1, Locale[] var2) {
        int var4 = var2.length;

        for (int var3 = 0; var3 < var4; ++var3) {
            Locale var5 = var2[var3];
            if ((TextUtils.isEmpty(var5.getLanguage()) || TextUtils.equals(var1.getLanguage(), var5.getLanguage())) && (TextUtils.isEmpty
                    (var5.getCountry()) || TextUtils.equals(var1.getCountry(), var5.getCountry()))) {
                return true;
            }
        }

        return false;
    }

    /**
     * NOTE: Move focus to specified key
     * @param index key index
     * @param type {@link KeyFocus#type} constant
     */
    private void moveFocusToIndex(int index, int type) {
        Key key = mMainKeyboardView.getKey(index);
        configureFocus(mTempKeyInfo, mRect, index, key, type);
        setTouchState(TOUCH_STATE_NO_TOUCH);
        setKbFocus(mTempKeyInfo, true, true);
    }

    private void offsetRect(Rect rect, View view) {
        rect.left = 0;
        rect.top = 0;
        rect.right = view.getWidth();
        rect.bottom = view.getHeight();
        mRootView.offsetDescendantRectToMyCoords(view, rect);
    }

    private void onToggleCapsLock() {
        onShiftDoubleClick(isCapsLockOn());
    }

    /**
     * NOTE: Init currently displayed keyboard<br/>
     * All keyboard settings applied here<br/>
     * This method is called constantly on new field
     * @param res resources (not used)
     * @param info current ime attributes
     */
    private void setImeOptions(Resources res, EditorInfo info) {
        // A field's plain text keyboard is always the loaded abc keyboard;
        // this must be reset for every field, otherwise a layout picked for
        // the previous field could stay attached to a text field.
        if (mAbcKeyboard == null) {
            mAbcKeyboard = new Keyboard(mContext, R.xml.qwerty_en_us);
        }
        mInitialMainKeyboard = mAbcKeyboard;

        boolean adaptive = LeanKeyPreferences.instance(mContext).isAdaptiveKeyboardEnabled();
        mFieldMode = adaptive
                ? LeanbackUtils.getFieldMode(info)
                : LeanbackUtils.FIELD_MODE_TEXT;

        mSuggestionsEnabled = true;
        mAutoEnterSpaceEnabled = false;
        mVoiceEnabled = true;
        mEscapeNorthEnabled = false;
        mVoiceKeyDismissesEnabled = false;

        if (info != null) {
            switch (LeanbackUtils.getInputTypeClass(info)) {
                case InputType.TYPE_CLASS_TEXT:
                    int variation = LeanbackUtils.getInputTypeVariation(info);
                    if (variation == InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                            || variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                            || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                            || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) {
                        mSuggestionsEnabled = true; // use suggestion widget as input indicator
                        mVoiceEnabled = false;
                    }
                    break;
                case InputType.TYPE_CLASS_NUMBER:
                case InputType.TYPE_CLASS_PHONE:
                case InputType.TYPE_CLASS_DATETIME:
                    mSuggestionsEnabled = true;
                    mVoiceEnabled = false;
                    break;
                default:
                    break;
            }

            if (mSuggestionsEnabled && (info.inputType & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) {
                mSuggestionsEnabled = false;
            }

            if (info.privateImeOptions != null) {
                if (info.privateImeOptions.contains(IME_PRIVATE_OPTIONS_ESCAPE_NORTH)) {
                    mEscapeNorthEnabled = true;
                }

                if (info.privateImeOptions.contains(IME_PRIVATE_OPTIONS_VOICE_DISMISS)) {
                    mVoiceKeyDismissesEnabled = true;
                }
            }
        }

        if (adaptive) {
            Keyboard adaptiveKeyboard = getAdaptiveKeyboard(mFieldMode);
            if (adaptiveKeyboard != null) {
                mInitialMainKeyboard = adaptiveKeyboard;
            }
        }

        if (mForceDisableSuggestions) {
            mSuggestionsEnabled = false;
        }

        mEnterKeyText = info != null ? info.actionLabel : null;
        if (TextUtils.isEmpty(mEnterKeyText)) {
            switch (info != null ? LeanbackUtils.getImeAction(info) : EditorInfo.IME_ACTION_NONE) {
                case EditorInfo.IME_ACTION_GO:
                    mEnterKeyTextResId = R.string.label_go_key;
                    return;
                case EditorInfo.IME_ACTION_SEARCH:
                    mEnterKeyTextResId = R.string.label_search_key;
                    return;
                case EditorInfo.IME_ACTION_SEND:
                    mEnterKeyTextResId = R.string.label_send_key;
                    return;
                case EditorInfo.IME_ACTION_NEXT:
                    mEnterKeyTextResId = R.string.label_next_key;
                    return;
                default:
                    mEnterKeyTextResId = R.string.label_done_key;
            }
        }

    }

    // Number/datetime/email keyboard for the active field. Returns null for
    // ordinary text fields (their layout is the loaded abc keyboard).
    private Keyboard getAdaptiveKeyboard(int fieldMode) {
        switch (fieldMode) {
            case LeanbackUtils.FIELD_MODE_NUMBER:
            case LeanbackUtils.FIELD_MODE_PHONE:
                if (mNumKeyboard == null) {
                    mNumKeyboard = new Keyboard(mContext, R.xml.number);
                }
                return mNumKeyboard;
            case LeanbackUtils.FIELD_MODE_DATETIME:
                return getCachedAdaptiveKeyboard(R.xml.datetime);
            case LeanbackUtils.FIELD_MODE_EMAIL:
                return getCachedAdaptiveKeyboard(R.xml.email);
            default:
                return null;
        }
    }

    private Keyboard getCachedAdaptiveKeyboard(int resId) {
        if (mAdaptiveKeyboard == null || mAdaptiveKeyboardResId != resId) {
            mAdaptiveKeyboard = new Keyboard(mContext, resId);
            mAdaptiveKeyboardResId = resId;
        }
        return mAdaptiveKeyboard;
    }

    /**
     * Move focus to specified key
     * @param focus key that will be focused
     * @param forceFocusChange force focus
     * @param animate animate transition
     */
    private void setKbFocus(final KeyFocus focus, final boolean forceFocusChange, final boolean animate) {
        boolean clicked = true;
        if (!focus.equals(mCurrKeyInfo) || forceFocusChange) {
            boolean wasVoice = mCurrKeyInfo.type == KeyFocus.TYPE_VOICE;
            LeanbackKeyboardView prevView = mPrevView;
            mPrevView = null;
            boolean overestimateWidth = false;
            boolean overestimateHeight = false;
            switch (focus.type) {
                case KeyFocus.TYPE_MAIN:
                    boolean showScale = false;
                    overestimateHeight = true;
                    if (focus.code != LeanbackKeyboardView.ASCII_SPACE) {
                        overestimateWidth = true;
                        showScale = true;
                    }

                    LeanbackKeyboardView mainView = mMainKeyboardView;
                    int index = focus.index;

                    boolean isClicked = false;
                    if (mTouchState == TOUCH_STATE_CLICK) {
                        isClicked = true;
                    }

                    mainView.setFocus(index, isClicked, showScale);
                    mPrevView = mMainKeyboardView;
                    break;
                case KeyFocus.TYPE_VOICE:
                    mVoiceButtonView.setMicFocused(true);
                    dismissMiniKeyboard();
                    break;
                case KeyFocus.TYPE_ACTION:
                    dismissMiniKeyboard();
                    break;
                case KeyFocus.TYPE_CLIPBOARD:
                    dismissMiniKeyboard();
                    break;
                case KeyFocus.TYPE_SUGGESTION:
                    dismissMiniKeyboard();
            }

            if (prevView != null && prevView != mPrevView) {
                if (mTouchState != TOUCH_STATE_CLICK) {
                    clicked = false;
                }

                prevView.setFocus(-1, clicked);
            }

            setSelectorToFocus(focus.rect, overestimateWidth, overestimateHeight, animate);
            // Keys always define the current row. A clipboard button defines it only when it is entered from
            // somewhere other than the keyboard / Enter button (i.e. when moving up/down inside the column).
            if (focus.type == KeyFocus.TYPE_MAIN
                    || (focus.type == KeyFocus.TYPE_CLIPBOARD
                    && mCurrKeyInfo.type != KeyFocus.TYPE_MAIN
                    && mCurrKeyInfo.type != KeyFocus.TYPE_ACTION)) {
                mRowAnchorY = focus.rect.centerY();
            }
            if (wasVoice && focus.type != KeyFocus.TYPE_VOICE) {
                // Focus left the microphone button: restore its normal icon.
                mVoiceButtonView.setMicFocused(false);
            }
            mCurrKeyInfo.set(focus);
        }
    }

    /**
     * Set keyboard shift sate
     * @param state one of the
     * {@link LeanbackKeyboardView#SHIFT_ON SHIFT_ON},
     * {@link LeanbackKeyboardView#SHIFT_OFF SHIFT_OFF},
     * {@link LeanbackKeyboardView#SHIFT_LOCKED SHIFT_LOCKED}
     * constants
     */
    private void setShiftState(int state) {
        mMainKeyboardView.setShiftState(state);
    }

    private void setTouchStateInternal(int state) {
        mTouchState = state;
    }

    /**
     * NOTE: Speech recognizer routine
     * @param context context
     */
    private void startRecognition(Context context) {
        if (PermissionHelpers.hasMicPermissions(context)) {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                mRecognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                mRecognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                mRecognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
                mSpeechRecognizer.setRecognitionListener(new MyVoiceRecognitionListener());

                mSpeechRecognizer.startListening(mRecognizerIntent);
            } else {
                mRecognizerIntentWrapper.setListener(searchText -> mVoiceListener.onVoiceResult(searchText));
                mRecognizerIntentWrapper.startListening();

                //String noRecognition = "Seems that the voice recognition is not enabled on your device";
                //
                //MessageHelpers.showLongMessage(context, noRecognition);
                //
                //Log.e(TAG, noRecognition);
            }
        } else {
            Helpers.startActivity(context, PermissionsActivity.class);
        }
    }

    public void alignSelector(final float x, final float y, final boolean playAnimation) {
        final float translatedX = x - (float) (mSelector.getWidth() / 2);
        final float translatedY = y - (float) (mSelector.getHeight() / 2);
        if (!playAnimation) {
            mSelector.setX(translatedX);
            mSelector.setY(translatedY);
        } else {
            mSelector.animate()
                     .x(translatedX)
                     .y(translatedY)
                     .setInterpolator(sMovementInterpolator)
                     .setDuration(MOVEMENT_ANIMATION_DURATION)
                     .start();
        }
    }

    public boolean areSuggestionsEnabled() {
        return mSuggestionsEnabled;
    }

    public void setSuggestionsEnabled(boolean enabled) {
        mSuggestionsEnabled = enabled;
        mForceDisableSuggestions = !enabled;
    }

    public void cancelVoiceRecording() {
        mVoiceAnimator.startExitAnimation();
    }

    public void clearSuggestions() {
        mSuggestions.removeAllViews();
        if (getCurrFocus().type == KeyFocus.TYPE_SUGGESTION) {
            resetFocusCursor();
        }
    }

    public boolean dismissMiniKeyboard() {
        boolean dismissed = mMainKeyboardView.dismissMiniKeyboard();
        setClipboardRowDimmed(false);
        return dismissed;
    }

    // The accent/variants mini-keyboard popup dims every other key on
    // mMainKeyboardView (see LeanbackKeyboardView#createKeyImageView,
    // mMiniKeyboardOnScreen/isInMiniKb alpha branch), but the 5 clipboard
    // action buttons (Clear/Select All/Copy/Cut/Paste) are separate Views
    // from mClipboardButtons, not entries in that grid - so they never
    // picked up the dim. Mirror the same alpha here so the whole keyboard
    // (main grid + action row) dims/undims together.
    private void setClipboardRowDimmed(boolean dimmed) {
        float alpha = dimmed
                ? mContext.getResources().getInteger(R.integer.inactive_mini_kb_alpha) / 255f
                : 1f;

        for (View button : mClipboardButtons) {
            if (button != null) {
                button.setAlpha(alpha);
            }
        }
    }

    public boolean enableAutoEnterSpace() {
        return mAutoEnterSpaceEnabled;
    }

    /**
     * Initialize {@link KeyFocus focus} variable based on supplied coordinates
     * @param x x coordinates
     * @param y y coordinates
     * @param focus result focus
     * @return whether focus is found or not
     */
    public boolean getBestFocus(final Float x, final Float y, final KeyFocus focus) {
        offsetRect(mRect, mActionButtonView);
        int actionLeft = mRect.left;
        offsetRect(mRect, mClipboardContainer);
        int clipboardLeft = mRect.left;
        offsetRect(mRect, mMainKeyboardView);
        int keyboardTop = mRect.top;
        Float newX = x;
        if (x == null) {
            newX = mX;
        }

        Float newY = y;
        if (y == null) {
            newY = mY;
        }

        // Focus may be restored before a pointer position has been recorded.
        // Use the keyboard center in that case instead of unboxing null.
        if (newX == null || newY == null) {
            offsetRect(mRect, mMainKeyboardView);
            if (newX == null) {
                newX = (float) mRect.centerX();
            }
            if (newY == null) {
                newY = (float) mRect.centerY();
            }
        }

        int count = mSuggestions.getChildCount();
        if (newY < (float) keyboardTop && count > 0 && (mSuggestionsEnabled || mShowingClipboardBuffer)) {
            for (actionLeft = 0; actionLeft < count; ++actionLeft) {
                View view = mSuggestions.getChildAt(actionLeft);
                offsetRect(mRect, view);
                if (newX < (float) mRect.right || actionLeft + 1 == count) {
                    view.requestFocus();
                    configureFocus(focus, mRect, actionLeft, KeyFocus.TYPE_SUGGESTION);
                    break;
                }
            }

            return true;
        } else if (newY < (float) keyboardTop && mEscapeNorthEnabled) {
            escapeNorth();
            return false;
        } else if (newX > (float) actionLeft) {
            offsetRect(mRect, mActionButtonView);
            configureFocus(focus, mRect, 0, KeyFocus.TYPE_ACTION);
            return true;
        } else if (newX > (float) clipboardLeft) {
            int nearestIdx = findNearestClipboardButton(newY);
            offsetRect(mRect, mClipboardButtons[nearestIdx]);
            configureFocus(focus, mRect, nearestIdx, KeyFocus.TYPE_CLIPBOARD);
            return true;
        } else {
            mX = newX;
            mY = newY;
            offsetRect(mRect, mMainKeyboardView);
            final float left = (float) mRect.left;
            final float top = (float) mRect.top;
            int keyIdx = mMainKeyboardView.getNearestIndex(newX - left, newY - top);
            Key key = mMainKeyboardView.getKey(keyIdx);
            configureFocus(focus, mRect, keyIdx, key, 0);
            return true;
        }
    }

    // Picks whichever of the 5 clipboard action buttons (Clear, Select
    // All, Copy, Cut, Paste) is vertically closest to the given y - used
    // so pressing right from any keyboard row lands on the button at
    // roughly the same height, rather than always the same one.
    private int findNearestClipboardButton(float y) {
        int nearestIdx = 0;
        int nearestDist = Integer.MAX_VALUE;
        for (int i = 0; i < mClipboardButtons.length; i++) {
            offsetRect(mRect, mClipboardButtons[i]);
            int dist = Math.abs((int) y - mRect.centerY());
            if (dist < nearestDist) {
                nearestDist = dist;
                nearestIdx = i;
            }
        }
        return nearestIdx;
    }

    public LeanbackKeyboardContainer.KeyFocus getCurrFocus() {
        return mCurrKeyInfo;
    }

    public int getCurrKeyCode() {
        int keyCode = 0;
        Key key = getKey(mCurrKeyInfo.type, mCurrKeyInfo.index);
        if (key != null && key.codes != null && key.codes.length > 0) {
            keyCode = key.codes[0];
        }

        return keyCode;
    }

    public Button getGoButton() {
        return mActionButtonView;
    }

    // Exposes the 5 clipboard action buttons (Clear, Select All, Copy,
    // Cut, Paste) so the controller can wire real click listeners on
    // them directly. They are plain clickable ImageButtons, so a direct
    // touch is consumed by the button itself before it ever reaches the
    // coordinate-based hit-testing in getBestFocus() (which exists for
    // D-pad/remote navigation) - relying on that math alone for touch
    // meant tapping a button could miss its exact (theme/size-dependent)
    // bounds and fall through to whatever main-keyboard key happens to
    // be underneath instead.
    /** Highlights the Move button while the keyboard is in "move" mode. */
    public void setMoveButtonActive(boolean active) {
        if (mMoveButton instanceof ImageView) {
            if (active) {
                ((ImageView) mMoveButton).setColorFilter(0xFFFFC107);
            } else {
                // Restore the selected theme tint after leaving move mode;
                // clearing the highlight alone also removes the pre-21 tint.
                mThemeManager.updateKeyboardTheme();
            }
        }
    }

    public int getClipboardButtonCount() {
        return mClipboardButtons.length;
    }

    public View getClipboardButton(int index) {
        return (index >= 0 && index < mClipboardButtons.length) ? mClipboardButtons[index] : null;
    }

    public Key getKey(int type, int index) {
        return type == KeyFocus.TYPE_MAIN ? this.mMainKeyboardView.getKey(index) : null;
    }

    public void updateCyclicFocus(int dir, KeyFocus oldFocus, KeyFocus newFocus) {
        // Moving away from one of the 5 clipboard buttons already has its
        // own correct left/right/up/down handling (see
        // getNextFocusInDirection's TYPE_CLIPBOARD case) - in particular,
        // pressing right onto the Enter/submit button from there is
        // intentional. The same-row heuristic below predates the
        // clipboard column and only really knows about the old single
        // action button, so it can misjudge these buttons as "not on the
        // same row" and bounce focus back into the keyboard instead.
        // Leave newFocus exactly as already computed in that case.
        if (oldFocus.type == KeyFocus.TYPE_CLIPBOARD) {
            return;
        }

        if (oldFocus.equals(newFocus) || LeanbackUtils.isSubmitButton(newFocus)) {
            if (LeanKeyPreferences.instance(mContext).isCyclicNavigationEnabled()) {
                if (dir == DIRECTION_RIGHT || dir == DIRECTION_LEFT) {
                    // The ring is: keys -> clipboard buttons -> Enter -> keys. Moving right already walks it in
                    // that order from every row, so moving left past the first key must enter it from the other
                    // end (Enter) from every row too, not only from the row the Enter button happens to be in.
                    if (dir == DIRECTION_LEFT && oldFocus.type == KeyFocus.TYPE_MAIN) {
                        // move focus to submit button
                        offsetRect(mRect, mActionButtonView);
                        configureFocus(newFocus, mRect, 0, KeyFocus.TYPE_ACTION);
                    } else {
                        offsetRect(mRect, mMainKeyboardView);
                        // x is relative to the keyboard view: 0 - leftmost key (wrapping right), width - rightmost key (wrapping left)
                        float x = dir == DIRECTION_RIGHT ? 0 : mRect.width();
                        // Row to return to: the one the user was moving along (not the Enter button's own row).
                        // Use its vertical CENTER: the top edge lies exactly on the row boundary and
                        // getNearestIndex() also subtracts the view's top padding, so the top edge landed one row higher.
                        int refY = oldFocus.rect.centerY();
                        if (oldFocus.type == KeyFocus.TYPE_ACTION && mRowAnchorY != Integer.MIN_VALUE) {
                            refY = mRowAnchorY;
                        }
                        float y = refY - mRect.top;
                        int keyIdx = mMainKeyboardView.getNearestIndex(x, y);
                        Key key = mMainKeyboardView.getKey(keyIdx);
                        configureFocus(newFocus, mRect, keyIdx, key, 0);
                    }
                } else if (dir == DIRECTION_DOWN || dir == DIRECTION_UP) {
                    if (!LeanbackUtils.isSubmitButton(oldFocus)) {
                        offsetRect(mRect, mMainKeyboardView);
                        float y = dir == DIRECTION_DOWN ? 0 : mRect.bottom; // 0 - topmost position, bottom - downmost
                        int delta = (oldFocus.rect.right - oldFocus.rect.left) / 2; // fix space position
                        int keyIdx = mMainKeyboardView.getNearestIndex(oldFocus.rect.left + delta - mRect.left, y);
                        Key key = mMainKeyboardView.getKey(keyIdx);
                        configureFocus(newFocus, mRect, keyIdx, key, 0);
                    }
                }
            } else if (dir == DIRECTION_UP) {
                // Hide the keyboard when moving focus out of the keyboard
                mContext.hideIme();
            }

            String direction = "UNKNOWN";

            switch (dir) {
                case LeanbackKeyboardContainer.DIRECTION_DOWN:
                    direction = "DOWN";
                    break;
                case LeanbackKeyboardContainer.DIRECTION_LEFT:
                    direction = "LEFT";
                    break;
                case LeanbackKeyboardContainer.DIRECTION_RIGHT:
                    direction = "RIGHT";
                    break;
                case LeanbackKeyboardContainer.DIRECTION_UP:
                    direction = "UP";
                    break;
            }

            LeanbackDebugLog.d(mContext, TAG, "Same key focus found! Direction: " + direction + " Key Label: " + oldFocus.label);
        }
    }

    public boolean getNextFocusInDirection(int direction, KeyFocus startFocus, KeyFocus nextFocus) {
        // Several branches below (Enter button right/down, last clipboard button down, ...) don't write
        // nextFocus at all. Without this the caller applied whatever stale focus was left in it, so focus
        // jumped to a previously visited key and the cyclic wrap check (old == new) never fired.
        if (nextFocus != startFocus) {
            nextFocus.set(startFocus);
        }

        switch (startFocus.type) {
            case KeyFocus.TYPE_MAIN:
                Key key = getKey(startFocus.type, startFocus.index);
                // getKey() returns null for a stale/out-of-range index (e.g.
                // focus restored across a keyboard switch) - treat it as a
                // key with no edge flags instead of crashing on edgeFlags.
                int edgeFlags = key != null ? key.edgeFlags : 0;
                float centerDelta = (float) startFocus.rect.height() / 2.0F;
                float centerX = (float) startFocus.rect.centerX();
                float centerY = (float) startFocus.rect.centerY();
                if (startFocus.code == LeanbackKeyboardView.ASCII_SPACE && mX != null) {
                    centerX = mX;
                }

                if ((direction & DIRECTION_LEFT) != 0) {
                    if ((edgeFlags & Keyboard.EDGE_LEFT) == 0) {
                        centerX = (float) startFocus.rect.left - centerDelta;
                    }
                } else if ((direction & DIRECTION_RIGHT) != 0) {
                    if ((edgeFlags & Keyboard.EDGE_RIGHT) != 0) {
                        offsetRect(mRect, mClipboardContainer);
                        centerX = (float) mRect.centerX();
                    } else {
                        centerX = (float) startFocus.rect.right + centerDelta;
                    }
                }

                if ((direction & DIRECTION_UP) != 0) {
                    centerDelta = (float) ((double) centerY - (double) startFocus.rect.height() * DIRECTION_STEP_MULTIPLIER);
                } else {
                    centerDelta = centerY;
                    if ((direction & DIRECTION_DOWN) != 0) {
                        centerDelta = (float) ((double) centerY + (double) startFocus.rect.height() * DIRECTION_STEP_MULTIPLIER);
                    }
                }

                getPhysicalPosition(centerX, centerDelta, mTempPoint);
                return getBestFocus(centerX, centerDelta, nextFocus);
            case KeyFocus.TYPE_VOICE:
            default:
                break;
            case KeyFocus.TYPE_ACTION:
                offsetRect(mRect, mClipboardContainer);
                if ((direction & DIRECTION_LEFT) != 0) {
                    // Land on the clipboard button of the row we came from, not of the Enter button's own row
                    float rowY = mRowAnchorY != Integer.MIN_VALUE ? (float) mRowAnchorY : (float) startFocus.rect.centerY();
                    return getBestFocus((float) mRect.centerX(), rowY, nextFocus);
                }

                if ((direction & DIRECTION_UP) != 0) {
                    offsetRect(mRect, mSuggestions);
                    return getBestFocus((float) startFocus.rect.centerX(), (float) mRect.centerY(), nextFocus);
                }
                break;
            case KeyFocus.TYPE_CLIPBOARD:
                if ((direction & DIRECTION_LEFT) != 0) {
                    offsetRect(mRect, mMainKeyboardView);
                    return getBestFocus((float) mRect.right, (float) startFocus.rect.centerY(), nextFocus);
                }

                if ((direction & DIRECTION_RIGHT) != 0) {
                    offsetRect(mRect, mActionButtonView);
                    return getBestFocus((float) mRect.centerX(), (float) startFocus.rect.centerY(), nextFocus);
                }

                if ((direction & DIRECTION_UP) != 0) {
                    if (startFocus.index > 0) {
                        int newIdx = startFocus.index - 1;
                        offsetRect(mRect, mClipboardButtons[newIdx]);
                        configureFocus(nextFocus, mRect, newIdx, KeyFocus.TYPE_CLIPBOARD);
                        return true;
                    }

                    if (mSuggestions.getChildCount() > 0 && (mSuggestionsEnabled || mShowingClipboardBuffer)) {
                        offsetRect(mRect, mSuggestions);
                        return getBestFocus((float) startFocus.rect.centerX(), (float) mRect.centerY(), nextFocus);
                    }

                    // With no suggestion row, getBestFocus() at the suggestion
                    // coordinates resolves back to this same action column.
                    // Move to the top right key instead of leaving D-pad focus
                    // stuck on the first clipboard action.
                    offsetRect(mRect, mMainKeyboardView);
                    return getBestFocus((float) (mRect.right - 1), (float) (mRect.top + 1), nextFocus);
                }

                if ((direction & DIRECTION_DOWN) != 0) {
                    if (startFocus.index < mClipboardButtons.length - 1) {
                        int newIdx = startFocus.index + 1;
                        offsetRect(mRect, mClipboardButtons[newIdx]);
                        configureFocus(nextFocus, mRect, newIdx, KeyFocus.TYPE_CLIPBOARD);
                        return true;
                    }

                    // The floating layout adds Move as a sixth button, below
                    // Paste. Keep vertical navigation connected to the main
                    // keyboard even when the action column is longer/shorter
                    // than its current layout.
                    offsetRect(mRect, mMainKeyboardView);
                    return getBestFocus((float) (mRect.right - 1), (float) (mRect.bottom - 1), nextFocus);
                }
                break;
            case KeyFocus.TYPE_SUGGESTION:
                if ((direction & DIRECTION_DOWN) != 0) {
                    offsetRect(mRect, mMainKeyboardView);
                    return getBestFocus((float) startFocus.rect.centerX(), (float) mRect.top, nextFocus);
                }

                if ((direction & DIRECTION_UP) != 0) {
                    if (mEscapeNorthEnabled) {
                        escapeNorth();
                        return true;
                    }
                } else {
                    boolean left = (direction & DIRECTION_LEFT) != 0;

                    boolean right = (direction & DIRECTION_RIGHT) != 0;

                    if (left || right) {
                        // Bounds of the suggestion strip itself. Using the root
                        // plus the strip's left/right margin ignored the root
                        // padding and the centred/offset keyboard position, so
                        // in the floating panel the selector could be clamped
                        // outside the suggestion row.
                        offsetRect(mRect, mSuggestionsContainer);
                        int leftCalc = mRect.left;
                        int rightCalc = mRect.right;
                        int focusIdx = startFocus.index;
                        byte delta;
                        if (left) {
                            delta = -1;
                        } else {
                            delta = 1;
                        }

                        int suggestIdx = focusIdx + delta;
                        View suggestion = mSuggestions.getChildAt(suggestIdx);
                        if (suggestion != null) {
                            offsetRect(mRect, suggestion);
                            if (mRect.left < leftCalc && mRect.right > rightCalc) {
                                mRect.left = leftCalc;
                                mRect.right = rightCalc;
                            } else if (mRect.left < leftCalc) {
                                mRect.right = mRect.width() + leftCalc;
                                mRect.left = leftCalc;
                            } else if (mRect.right > rightCalc) {
                                mRect.left = rightCalc - mRect.width();
                                mRect.right = rightCalc;
                            }

                            suggestion.requestFocus();
                            configureFocus(nextFocus, mRect, suggestIdx, KeyFocus.TYPE_SUGGESTION);
                            return true;
                        }
                    }
                }
        }

        return true;
    }

    public CharSequence getSuggestionText(int idx) {
        CharSequence result = null;
        if (idx >= 0) {
            if (idx < mSuggestions.getChildCount()) {
                Button btn = mSuggestions.getChildAt(idx).findViewById(R.id.text);
                if (btn != null) {
                    result = btn.getText();
                }
            }
        }

        return result;
    }

    public int getTouchState() {
        return mTouchState;
    }

    public RelativeLayout getView() {
        return mRootView;
    }

    public boolean isCapsLockOn() {
        return mMainKeyboardView.getShiftState() == LeanbackKeyboardView.SHIFT_LOCKED;
    }

    public boolean isCurrKeyShifted() {
        return mMainKeyboardView.isShifted();
    }

    public boolean isMiniKeyboardOnScreen() {
        return mMainKeyboardView.isMiniKeyboardOnScreen();
    }

    public boolean isVoiceEnabled() {
        return mVoiceEnabled;
    }

    public boolean isVoiceVisible() {
        return mVoiceButtonView.getVisibility() == View.VISIBLE;
    }

    public void destroy() {
        stopVoiceRecognition();

        if (mSpeechRecognizer != null) {
            try {
                mSpeechRecognizer.destroy();
            } catch (RuntimeException ignored) {
                // recognizer service may already be gone
            }
            mSpeechRecognizer = null;
        }

        // The fallback voice activity keeps the callback in a static field:
        // drop it so a destroyed keyboard never receives a late result.
        if (mRecognizerIntentWrapper != null) {
            mRecognizerIntentWrapper.clearListener();
        }
    }

    /**
     * Stops speech input at once, without the closing animation. Called when
     * the keyboard hides or a new field starts while voice input is still
     * listening: the old recognizer must not deliver its result into the new
     * field or show an error toast after the keyboard is gone.
     */
    public void stopVoiceRecognition() {
        if (mVoiceAnimator != null) {
            mVoiceAnimator.cancel();
        }

        if (mSpeechRecognizer != null) {
            try {
                mSpeechRecognizer.cancel();
                mSpeechRecognizer.setRecognitionListener(null);
            } catch (RuntimeException ignored) {
                // recognizer service may already be gone
            }
        }
    }

    public void onInitInputView() {
        mRowAnchorY = Integer.MIN_VALUE;
        resetFocusCursor();
        mSelector.setVisibility(View.VISIBLE);
    }

    public boolean onKeyLongPress() {
        int keyCode = mCurrKeyInfo.code;
        if (keyCode == LeanbackKeyboardView.KEYCODE_SHIFT) {
            onToggleCapsLock();
            setTouchState(LeanbackKeyboardContainer.TOUCH_STATE_NO_TOUCH);
            return true;
        } else if (keyCode == LeanbackKeyboardView.ASCII_SPACE) {
            LeanbackUtils.showKeyboardPicker(mContext);
            // Keyboard may stuck on screen. Fixing it...
            mContext.stopSelf();
            // Revert button touch states to normal
            setTouchState(LeanbackKeyboardContainer.TOUCH_STATE_NO_TOUCH);
            return true;
        } else if (keyCode == LeanbackKeyboardView.KEYCODE_LANG_TOGGLE) {
            Helpers.startActivity(mContext, KbSettingsActivity.class);
            mContext.hideIme();
            return true;
        } else {
            if (mCurrKeyInfo.type == KeyFocus.TYPE_MAIN) {
                mMainKeyboardView.onKeyLongPress();
                if (mMainKeyboardView.isMiniKeyboardOnScreen()) {
                    setClipboardRowDimmed(true);
                    mMiniKbKeyIndex = mCurrKeyInfo.index;
                    moveFocusToIndex(mMainKeyboardView.getBaseMiniKbIndex(), KeyFocus.TYPE_MAIN);
                    return true;
                }
            }

            return false;
        }
    }

    public void onModeChangeClick() {
        dismissMiniKeyboard();
        if (mSymKeyboard == null) {
            return;
        }
        // Compare in this direction: the view may hold a KeyboardWrapper
        // (scaled keyboard), and only the wrapper knows how to compare
        // itself with the plain mSymKeyboard.
        Keyboard shown = mMainKeyboardView.getKeyboard();
        if (shown != null && shown.equals(mSymKeyboard)) {
            mMainKeyboardView.setKeyboard(mInitialMainKeyboard != null ? mInitialMainKeyboard : mAbcKeyboard);
        } else {
            mMainKeyboardView.setKeyboard(mSymKeyboard);
        }
        // The old focus belonged to the previous layout's keys.
        resetFocusCursor();
    }

    public void onPeriodEntry() {
        if (mMainKeyboardView.isShifted()) {
            if (!isCapsLockOn() && !mCapCharacters && !mCapWords && !mCapSentences) {
                setShiftState(LeanbackKeyboardView.SHIFT_OFF);
            }
        } else if (isCapsLockOn() || mCapCharacters || mCapWords || mCapSentences) {
            setShiftState(LeanbackKeyboardView.SHIFT_ON);
        }
    }

    public void onShiftClick() {
        byte state;
        if (mMainKeyboardView.isShifted()) {
            state = LeanbackKeyboardView.SHIFT_OFF;
        } else {
            state = LeanbackKeyboardView.SHIFT_ON;
        }

        setShiftState(state);
    }

    public void onShiftDoubleClick(boolean wasCapsLockOn) {
        byte state;
        if (wasCapsLockOn) {
            state = LeanbackKeyboardView.SHIFT_OFF;
        } else {
            state = LeanbackKeyboardView.SHIFT_LOCKED;
        }

        setShiftState(state);
    }

    public void onSpaceEntry() {
        clearClipboardBufferIfShowing();
        if (mMainKeyboardView.isShifted()) {
            if (!isCapsLockOn() && !mCapCharacters && !mCapWords) {
                setShiftState(LeanbackKeyboardView.SHIFT_OFF);
            }
        } else if (isCapsLockOn() || mCapCharacters || mCapWords) {
            setShiftState(LeanbackKeyboardView.SHIFT_ON);
        }
    }

    public void onStartInput(EditorInfo info) {
        setImeOptions(mContext.getResources(), info);
        mLabel = LeanbackUtils.getEditorLabel(info);
    }

    @SuppressLint("NewApi")
    public void onStartInputView() {
        // A new field must not inherit the previous field's clipboard list.
        clearClipboardBufferIfShowing();
        mClipboardBufferFullText.clear();
        clearSuggestions();
        setSuggestionsRowVisible(mSuggestionsEnabled);
        if (mInitialMainKeyboard == null) {
            mInitialMainKeyboard = mAbcKeyboard;
        }
        mMainKeyboardView.setKeyboard(mInitialMainKeyboard);
        // Focus was computed in onStartInput() while the previous field's
        // layout could still be attached to the view - place it again on
        // the layout that is actually shown now (e.g. number/email).
        resetFocusCursor();
        mVoiceButtonView.setMicEnabled(mVoiceEnabled);
        resetVoice();
        dismissMiniKeyboard();
        if (!TextUtils.isEmpty(mEnterKeyText)) {
            mActionButtonView.setText(mEnterKeyText);
            mActionButtonView.setContentDescription(mEnterKeyText);
        } else {
            mActionButtonView.setText(mEnterKeyTextResId);
            mActionButtonView.setContentDescription(mContext.getString(mEnterKeyTextResId));
        }

        if (mCapCharacters) {
            setShiftState(LeanbackKeyboardView.SHIFT_LOCKED);
        } else if (!mCapSentences && !mCapWords) {
            setShiftState(LeanbackKeyboardView.SHIFT_OFF);
        } else {
            setShiftState(LeanbackKeyboardView.SHIFT_ON);
        }
    }

    public void onTextEntry() {
        clearClipboardBufferIfShowing();
        if (mMainKeyboardView.isShifted()) {
            if (!isCapsLockOn() && !mCapCharacters) {
                setShiftState(LeanbackKeyboardView.SHIFT_OFF);
            }
        } else if (isCapsLockOn() || mCapCharacters) {
            setShiftState(LeanbackKeyboardView.SHIFT_LOCKED);
        }

        if (dismissMiniKeyboard()) {
            moveFocusToIndex(mMiniKbKeyIndex, KeyFocus.TYPE_MAIN);
        }

    }

    // Shows/hides the suggestions row. Kept separate because the clipboard
    // buffer list uses the same row even while suggestions are switched off.
    private void setSuggestionsRowVisible(boolean visible) {
        LayoutParams params = (LayoutParams) mKeyboardsContainer.getLayoutParams();
        if (visible) {
            params.removeRule(RelativeLayout.ALIGN_PARENT_TOP);
            mSuggestionsContainer.setVisibility(View.VISIBLE);
            mSuggestionsBg.setVisibility(View.VISIBLE);
        } else {
            params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            mSuggestionsContainer.setVisibility(View.GONE);
            mSuggestionsBg.setVisibility(View.GONE);
        }

        mKeyboardsContainer.setLayoutParams(params);
    }

    public void onVoiceClick() {
        if (mVoiceButtonView != null) {
            mVoiceButtonView.onClick();
        }

    }

    public void resetFocusCursor() {
        offsetRect(mRect, mMainKeyboardView);
        mX = (float) ((double) mRect.left + (double) mRect.width() * 0.45D);
        mY = (float) ((double) mRect.top + (double) mRect.height() * 0.375D);
        getBestFocus(mX, mY, mTempKeyInfo);
        setKbFocus(mTempKeyInfo, true, false);
        setTouchStateInternal(0);
        mSelectorAnimator.reverse();
        mSelectorAnimator.end();
    }

    public void resetVoice() {
        // A new field must not inherit a still-listening recognizer or a
        // microphone stuck in the listening icon/state from the old one.
        stopVoiceRecognition();
        mVoiceButtonView.showNotListening();
        mVoiceButtonView.setMicFocused(false);
        mMainKeyboardView.setAlpha(mAlphaIn);
        mActionButtonView.setAlpha(mAlphaIn);
        // The voice enter-animation hides the clipboard column as well
        // (see VoiceIntroAnimator) - without restoring it here, closing the
        // keyboard while the voice overlay is up left those 5 buttons
        // invisible the next time the keyboard opened.
        mClipboardContainer.setAlpha(mAlphaIn);
        mVoiceButtonView.setAlpha(mAlphaOut);
        mMainKeyboardView.setVisibility(View.VISIBLE);
        mActionButtonView.setVisibility(View.VISIBLE);
        mClipboardContainer.setVisibility(View.VISIBLE);
        mVoiceButtonView.setVisibility(View.INVISIBLE);
    }

    public void setDismissListener(DismissListener listener) {
        mDismissListener = listener;
    }

    public void setFocus(KeyFocus focus) {
        setKbFocus(focus, false, true);
    }

    public void setFocus(KeyFocus focus, final boolean animate) {
        setKbFocus(focus, false, animate);
    }

    /**
     * NOTE: Draw selection over the focused key.<br/>
     * Show selection animation when moving from one button to another.
     */
    public void setSelectorToFocus(Rect rect, boolean overestimateWidth, boolean overestimateHeight, boolean animate) {
        if (mSelector.getWidth() != 0 && mSelector.getHeight() != 0 && rect.width() != 0 && rect.height() != 0) {
            final float width = (float) rect.width();
            final float height = (float) rect.height();
            float heightOver = height;
            if (overestimateHeight) {
                heightOver = height * mOverestimate;
            }

            float widthOver = width;
            if (overestimateWidth) {
                widthOver = width * mOverestimate;
            }

            float deltaY = heightOver;
            float deltaX = widthOver;
            float maxDelta = Math.max(widthOver, heightOver);
            float minDelta = Math.min(widthOver, heightOver);
            if ((double) (maxDelta / minDelta) < 1.1D) {
                deltaY = maxDelta;
                deltaX = maxDelta;
            }

            final float x = rect.exactCenterX() - deltaX / 2.0F;
            final float y = rect.exactCenterY() - deltaY / 2.0F;
            mSelectorAnimation.cancel();

            // Fix 9-patch stretching for square keys (especially on large keyboard).
            if (Math.abs(deltaX - deltaY) < 1) { // is square
                mKeySelector.setBackground(mKeySelectorSquare);
            } else {
                mKeySelector.setBackground(mKeySelectorStretched);
            }

            if (animate) {
                mSelectorAnimation.reset();
                mSelectorAnimation.setAnimationBounds(x, y, deltaX, deltaY);
                mSelector.startAnimation(mSelectorAnimation);
            } else {
                mSelectorAnimation.setValues(x, y, deltaX, deltaY);
            }
        }
    }

    /**
     * Set touch state
     * @param state state e.g. {@link LeanbackKeyboardContainer#TOUCH_STATE_CLICK LeanbackKeyboardContainer.TOUCH_STATE_CLICK}
     */
    public void setTouchState(final int state) {
        switch (state) {
            case TOUCH_STATE_NO_TOUCH:
                if (mTouchState == TOUCH_STATE_TOUCH_MOVE || mTouchState == TOUCH_STATE_CLICK) {
                    mSelectorAnimator.reverse();
                }
                break;
            case TOUCH_STATE_TOUCH_SNAP:
                if (mTouchState == TOUCH_STATE_CLICK) {
                    mSelectorAnimator.reverse();
                } else if (mTouchState == TOUCH_STATE_TOUCH_MOVE) {
                    mSelectorAnimator.reverse();
                }
                break;
            case TOUCH_STATE_TOUCH_MOVE:
                if (mTouchState == TOUCH_STATE_NO_TOUCH || mTouchState == TOUCH_STATE_TOUCH_SNAP) {
                    mSelectorAnimator.start();
                }
                break;
            case TOUCH_STATE_CLICK:
                if (mTouchState == TOUCH_STATE_NO_TOUCH || mTouchState == TOUCH_STATE_TOUCH_SNAP) {
                    mSelectorAnimator.start();
                }
        }

        setTouchStateInternal(state);
        setKbFocus(mCurrKeyInfo, true, true);
    }

    public void setVoiceListener(VoiceListener listener) {
        mVoiceListener = listener;
    }

    public void setSuggestionClickListener(SuggestionClickListener listener) {
        mSuggestionClickListener = listener;
    }

    public interface SuggestionClickListener {
        void onSuggestionClick(int index);
    }

    public void startVoiceRecording() {
        if (mVoiceEnabled) {
            if (!mVoiceKeyDismissesEnabled) {
                mVoiceAnimator.startEnterAnimation();
            } else {
                mDismissListener.onDismiss(true);
            }
        }
    }

    /**
     * Switch to next keyboard (looped).
     * {@link KeyboardManager KeyboardManager} is the source behind all keyboard implementations
     */
    /**
     * True if the user has more than one keyboard/language enabled, i.e.
     * there is actually something for switchToNextKeyboard() to switch to.
     */
    public boolean hasMultipleKeyboards() {
        return mKeyboardManager.hasMultipleKeyboards();
    }

    public void switchToNextKeyboard() {
        // Only one keyboard/language enabled: there is nothing to switch to,
        // so offer the layout picker instead. Checked by count, not by
        // comparing the shown keyboard with the next abc keyboard - that
        // comparison failed while a symbol or adaptive layout was shown.
        if (!mKeyboardManager.hasMultipleKeyboards()) {
            Helpers.startActivity(mContext, KbLayoutActivity.class);
            mContext.hideIme();
            return;
        }

        KeyboardData nextKeyboard = mKeyboardManager.next();
        if (nextKeyboard == null) {
            return;
        }

        mAbcKeyboard = nextKeyboard.abcKeyboard;
        mSymKeyboard = nextKeyboard.symKeyboard;
        mNumKeyboard = nextKeyboard.numKeyboard;

        // In an adaptive field (numbers, phone, date, email) keep showing
        // the field-specific layout; the language switch still changes the
        // abc keyboard used next time a text field is opened.
        Keyboard shownKeyboard = mAbcKeyboard;
        if (mFieldMode != LeanbackUtils.FIELD_MODE_TEXT) {
            Keyboard adaptiveKeyboard = getAdaptiveKeyboard(mFieldMode);
            if (adaptiveKeyboard != null) {
                shownKeyboard = adaptiveKeyboard;
            }
        }

        mInitialMainKeyboard = shownKeyboard;
        mMainKeyboardView.setKeyboard(shownKeyboard);
        resetFocusCursor();
    }

    public void updateAddonKeyboard() {
        mKeyboardManager.load(); // force reload to fix such errors as invisible kbd
        KeyboardData keyboard = mKeyboardManager.get();
        if (keyboard == null) {
            // No enabled layout could be loaded - use the built-in English
            // layouts instead of leaving the view with no keyboard.
            mAbcKeyboard = new Keyboard(mContext, R.xml.qwerty_en_us);
            mSymKeyboard = new Keyboard(mContext, R.xml.sym_en_us);
            mNumKeyboard = new Keyboard(mContext, R.xml.number);
        } else {
            mAbcKeyboard = keyboard.abcKeyboard;
            mSymKeyboard = keyboard.symKeyboard;
            mNumKeyboard = keyboard.numKeyboard;
        }

        // This method also runs when the IME view is hidden and shown again
        // (reInitKeyboard) and on a layout-list change. Keep the current
        // field's adaptive layout in that case instead of falling back to
        // the letter layout; the next field re-selects it in setImeOptions().
        Keyboard shownKeyboard = mAbcKeyboard;
        if (mFieldMode != LeanbackUtils.FIELD_MODE_TEXT) {
            Keyboard adaptiveKeyboard = getAdaptiveKeyboard(mFieldMode);
            if (adaptiveKeyboard != null) {
                shownKeyboard = adaptiveKeyboard;
            }
        }
        mInitialMainKeyboard = shownKeyboard;
        mMainKeyboardView.setKeyboard(shownKeyboard);

        mThemeManager.updateKeyboardTheme();
    }

    public void updateSuggestions(ArrayList<String> suggestions) {
        clearClipboardBufferIfShowing();
        addUserInputToSuggestions(suggestions);
        populateSuggestionsViews(suggestions);
    }

    // Same as updateSuggestions(), but skips addUserInputToSuggestions -
    // which unconditionally overwrites item 0 with the *whole* field's
    // text. That's harmless for the old domain-suggestion behaviour, but
    // it would clobber Learn Keyboard's actual best-ranked suggestion,
    // bumping it out of the top slot (or off the row entirely). Learn
    // Keyboard's suggestions go through this instead.
    public void updateSuggestionsRaw(ArrayList<String> suggestions) {
        clearClipboardBufferIfShowing();
        populateSuggestionsViews(suggestions);
    }

    private void clearClipboardBufferIfShowing() {
        if (mShowingClipboardBuffer) {
            mShowingClipboardBuffer = false;
            mClipboardBufferFullText.clear();

            if (mMainKeyboardView != null) {
                mMainKeyboardView.setClipboardBufferActive(false);
            }

            // Undo the temporary show from showClipboardBuffer().
            setSuggestionsRowVisible(mSuggestionsEnabled);
        }
    }

    // Populates the suggestions row views from the given list, without
    // addUserInputToSuggestions overwriting item 0 with whatever's
    // currently being typed. Normal word suggestions go through
    // updateSuggestions() above; the "Буфер" clipboard history uses this
    // directly so its item order/text stays exactly what was given.
    private void populateSuggestionsViews(List<String> suggestions) {
        int oldCount = mSuggestions.getChildCount();
        int newCount = suggestions.size();
        if (newCount < oldCount) {
            mSuggestions.removeViews(newCount, oldCount - newCount);
        } else if (newCount > oldCount) {
            while (oldCount < newCount) {
                View suggestion = mContext.getLayoutInflater().inflate(R.layout.candidate, mSuggestions, false);
                mSuggestions.addView(suggestion);
                ++oldCount;
            }
        }

        for (oldCount = 0; oldCount < newCount; ++oldCount) {
            Button suggestion = mSuggestions.getChildAt(oldCount).findViewById(R.id.text);
            suggestion.setText(suggestions.get(oldCount));
            suggestion.setContentDescription(suggestions.get(oldCount));
            // The button is clickable, so a tap on it was consumed and did
            // nothing (the root touch handler never saw it). Give it a real
            // click listener; the view keeps its position, so the captured
            // index stays correct when the list is reused.
            final int suggestionIndex = oldCount;
            suggestion.setOnClickListener(v -> {
                if (mSuggestionClickListener != null) {
                    mSuggestionClickListener.onSuggestionClick(suggestionIndex);
                }
            });
        }

        if (getCurrFocus().type == KeyFocus.TYPE_SUGGESTION) {
            resetFocusCursor();
        }

        mThemeManager.updateSuggestionsTheme();
    }

    /**
     * Useful for password fields
     */
    private void addUserInputToSuggestions(ArrayList<String> suggestions) {
        InputConnection connection = mContext.getCurrentInputConnection();

        if (connection != null) {
            String editorText = LeanbackUtils.getEditorText(connection);

            if (editorText.isEmpty()) {
                editorText = mLabel;
            }

            if (suggestions.size() == 0) {
                suggestions.add(editorText);
            } else {
                suggestions.set(0, editorText);
            }
        }
    }

    public void onLangKeyClick() {
        switchToNextKeyboard();
    }

    // Max characters shown per item in the suggestions row when
    // browsing the "Буфер" clipboard history, so long copied text
    // doesn't overflow/break the row. The full, untruncated text is
    // still what actually gets pasted - see mClipboardBufferFullText.
    private static final int CLIPBOARD_BUFFER_DISPLAY_LIMIT = 14;
    private List<String> mClipboardBufferFullText = new ArrayList<>();

    public void onClipboardClick(InputListener listener) {
        if (mShowingClipboardBuffer) {
            hideClipboardBuffer();
        } else {
            showClipboardBuffer();
        }
    }

    private void showClipboardBuffer() {
        // Pick up whatever is on the system clipboard right now (copied in
        // another app, before this service started, ...), so the list is
        // never behind it. Does nothing when sync is switched off.
        SystemClipboard.importToHistory(mContext);

        List<String> history = LeanKeyPreferences.instance(mContext).getClipboardHistory();

        mClipboardBufferFullText.clear();
        mClipboardBufferFullText.addAll(history);

        ArrayList<String> displayItems = new ArrayList<>();
        for (String item : history) {
            String oneLine = item.replace('\n', ' ').trim();
            if (oneLine.length() > CLIPBOARD_BUFFER_DISPLAY_LIMIT) {
                oneLine = oneLine.substring(0, CLIPBOARD_BUFFER_DISPLAY_LIMIT) + "…";
            }
            displayItems.add(oneLine);
        }

        mShowingClipboardBuffer = true;
        // The buffer list shares the suggestions row - show it even when
        // word suggestions are switched off in Settings.
        setSuggestionsRowVisible(true);
        populateSuggestionsViews(displayItems);

        if (mMainKeyboardView != null) {
            mMainKeyboardView.setClipboardBufferActive(true);
        }
    }

    public void hideClipboardBuffer() {
        mShowingClipboardBuffer = false;
        mClipboardBufferFullText.clear();
        populateSuggestionsViews(new ArrayList<>());
        setSuggestionsRowVisible(mSuggestionsEnabled);

        if (mMainKeyboardView != null) {
            mMainKeyboardView.setClipboardBufferActive(false);
        }
    }

    public boolean isShowingClipboardBuffer() {
        return mShowingClipboardBuffer;
    }

    public CharSequence getClipboardBufferText(int idx) {
        if (idx >= 0 && idx < mClipboardBufferFullText.size()) {
            return mClipboardBufferFullText.get(idx);
        }

        return null;
    }

    public interface DismissListener {
        void onDismiss(boolean fromVoice);
    }

    public static class KeyFocus {
        public static final int TYPE_ACTION = 2;
        public static final int TYPE_CLIPBOARD = 4;
        public static final int TYPE_INVALID = -1;
        public static final int TYPE_MAIN = 0;
        public static final int TYPE_SUGGESTION = 3;
        public static final int TYPE_VOICE = 1;
        int code;
        int index;
        CharSequence label;
        final Rect rect = new Rect();
        int type = TYPE_INVALID;

        @Override
        public boolean equals(Object obj) {
            if (this != obj) {
                if (obj == null || this.getClass() != obj.getClass()) {
                    return false;
                }

                KeyFocus focus = (KeyFocus) obj;

                if (this.code != focus.code) {
                    return false;
                }

                if (this.index != focus.index) {
                    return false;
                }

                if (this.type != focus.type) {
                    return false;
                }

                // equality must be commutative
                if (this.label == null && focus.label != null) {
                    return false;
                }

                if (this.label != null && !this.label.equals(focus.label)) {
                    return false;
                }

                if (!this.rect.equals(focus.rect)) {
                    return false;
                }
            }

            return true;
        }

        @Override
        public int hashCode() {
            int hash = this.rect.hashCode();
            int index = this.index;
            int type = this.type;
            int code = this.code;
            int salt;
            if (this.label != null) {
                salt = this.label.hashCode();
            } else {
                salt = 0;
            }

            return (((hash * 31 + index) * 31 + type) * 31 + code) * 31 + salt;
        }

        public void set(KeyFocus focus) {
            this.index = focus.index;
            this.type = focus.type;
            this.code = focus.code;
            this.label = focus.label;
            this.rect.set(focus.rect);
        }

        @Override
        public String toString() {
            return "[type: " + this.type + ", index: " + this.index + ", code: " + this.code + ", label: " + this.label + ", rect: " + this.rect + "]";
        }
    }

    private class ScaleAnimation extends Animation {
        private float mEndHeight;
        private float mEndWidth;
        private float mEndX;
        private float mEndY;
        private final ViewGroup.LayoutParams mParams;
        private float mStartHeight;
        private float mStartWidth;
        private float mStartX;
        private float mStartY;
        private final View mView;

        public ScaleAnimation(FrameLayout view) {
            mView = view;
            mParams = view.getLayoutParams();
            setDuration(MOVEMENT_ANIMATION_DURATION);
            setInterpolator(sMovementInterpolator);
        }

        @Override
        protected void applyTransformation(float interpolatedTime, Transformation transformation) {
            if (interpolatedTime == 0.0F) {
                mStartX = mView.getX();
                mStartY = mView.getY();
                mStartWidth = (float) mParams.width;
                mStartHeight = (float) mParams.height;
            } else {
                setValues((mEndX - mStartX) * interpolatedTime + mStartX,
                            (mEndY - mStartY) * interpolatedTime + mStartY,
                            (float) ((int) ((mEndWidth - mStartWidth) * interpolatedTime + mStartWidth)),
                            (float) ((int) ((mEndHeight - mStartHeight) * interpolatedTime + mStartHeight)));
            }
        }

        public void setAnimationBounds(float x, float y, float width, float height) {
            mEndX = x;
            mEndY = y;
            mEndWidth = width;
            mEndHeight = height;
        }

        public void setValues(float x, float y, float width, float height) {
            mView.setX(x);
            mView.setY(y);
            mParams.width = (int) width;
            mParams.height = (int) height;
            mView.setLayoutParams(mParams);
            mView.requestLayout();
        }
    }

    private class VoiceIntroAnimator {
        private AnimatorListener mEnterListener;
        private AnimatorListener mExitListener;
        private ValueAnimator mValueAnimator;

        public VoiceIntroAnimator(AnimatorListener enterListener, AnimatorListener exitListener) {
            mEnterListener = enterListener;
            mExitListener = exitListener;
            mValueAnimator = ValueAnimator.ofFloat(mAlphaOut, mAlphaIn);
            mValueAnimator.setDuration(mVoiceAnimDur);
            mValueAnimator.setInterpolator(new AccelerateInterpolator());
        }

        private void start(final boolean enterVoice) {
            mValueAnimator.cancel();
            mValueAnimator.removeAllListeners();

            AnimatorListener listener;

            if (enterVoice) {
                listener = mEnterListener;
            } else {
                listener = mExitListener;
            }

            mValueAnimator.addListener(listener);
            mValueAnimator.removeAllUpdateListeners();
            mValueAnimator.addUpdateListener(animation -> {
                float scale = (Float) mValueAnimator.getAnimatedValue();
                float calcOpacity = mAlphaIn + mAlphaOut - scale;
                float opacity;
                if (enterVoice) {
                    opacity = calcOpacity;
                } else {
                    opacity = scale;
                }

                if (enterVoice) {
                    calcOpacity = scale;
                }

                mMainKeyboardView.setAlpha(opacity);
                mActionButtonView.setAlpha(opacity);
                mClipboardContainer.setAlpha(opacity);
                mVoiceButtonView.setAlpha(calcOpacity);
                if (scale == mAlphaOut) {
                    if (!enterVoice) {
                        mMainKeyboardView.setVisibility(View.VISIBLE);
                        mActionButtonView.setVisibility(View.VISIBLE);
                        mClipboardContainer.setVisibility(View.VISIBLE);
                        return;
                    }

                    mVoiceButtonView.setVisibility(View.VISIBLE);
                } else if (scale == mAlphaIn) {
                    if (enterVoice) {
                        mMainKeyboardView.setVisibility(View.INVISIBLE);
                        mActionButtonView.setVisibility(View.INVISIBLE);
                        mClipboardContainer.setVisibility(View.INVISIBLE);
                        return;
                    }

                    mVoiceButtonView.setVisibility(View.INVISIBLE);
                }
            });
            mValueAnimator.start();
        }

        void cancel() {
            mValueAnimator.cancel();
            mValueAnimator.removeAllListeners();
            mValueAnimator.removeAllUpdateListeners();
        }

        void startEnterAnimation() {
            if (!isVoiceVisible() && !mValueAnimator.isRunning()) {
                start(true);
            }
        }

        void startExitAnimation() {
            if (isVoiceVisible() && !mValueAnimator.isRunning()) {
                start(false);
            }
        }
    }

    public interface VoiceListener {
        void onVoiceResult(String result);
    }

    private class MyVoiceRecognitionListener implements RecognitionListener {
        @Override
        public void onBeginningOfSpeech() {
            mVoiceButtonView.showRecording();
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
            // NOP
        }

        @Override
        public void onEndOfSpeech() {
            mVoiceButtonView.showRecognizing();
        }

        @Override
        public void onError(int error) {
            cancelVoiceRecording();

            String errorMsg;

            switch (error) {
                case SpeechRecognizer.ERROR_SERVER:
                    errorMsg = "recognizer error server error";
                    break;
                case SpeechRecognizer.ERROR_CLIENT:
                    errorMsg = "recognizer error client error";
                    break;
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                    errorMsg = "recognizer error speech timeout";
                    break;
                case SpeechRecognizer.ERROR_NO_MATCH:
                    errorMsg = "recognizer error no match";
                    break;
                default:
                    errorMsg = "recognizer other error " + error;
            }

            MessageHelpers.showLongMessage(mContext, errorMsg);

            LeanbackDebugLog.d(mContext, TAG, errorMsg);
        }

        @Override
        public void onEvent(int eventType, Bundle bundle) {
            // NOP
        }

        @Override
        public void onPartialResults(Bundle bundle) {
            // NOP
        }

        @Override
        public void onReadyForSpeech(Bundle bundle) {
            mVoiceButtonView.showListening();
        }

        @Override
        public void onResults(Bundle bundle) {
            List<String> results = bundle == null ? null
                    : bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);

            if (results != null && !results.isEmpty() && mVoiceListener != null) {
                mVoiceListener.onVoiceResult(results.get(0));
            }

            cancelVoiceRecording();
        }

        // TODO: not fully decompiled and may contains bugs
        @Override
        public void onRmsChanged(float rmsdB) {
            // RecognitionListener's RMS scale varies by device. Keep it
            // within the meter's 0..100 contract so one unusual reading
            // cannot throw out of the callback and stop voice input.
            int speechLevel = (int) Math.min(100f, Math.max(0f, rmsdB) * 10f);
            mSpeechLevelSource.setSpeechLevel(speechLevel);
        }
    }
}
