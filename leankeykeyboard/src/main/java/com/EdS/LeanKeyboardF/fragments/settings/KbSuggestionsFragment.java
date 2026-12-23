package com.EdS.LeanKeyboardF.fragments.settings;

import android.content.Context;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.leanback.widget.GuidanceStylist.Guidance;
import com.EdS.LeanKeyboardF.helpers.MessageHelpers;
import com.EdS.LeanKeyboardF.utils.LeanKeyPreferences;
import com.EdS.LeanKeyboardF.utils.LearningDictionary;
import com.EdS.LeanKeyboardF.R;

public class KbSuggestionsFragment extends BaseSettingsFragment {
    private LeanKeyPreferences mPrefs;
    private Context mContext;

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);

        mContext = context;
        mPrefs = LeanKeyPreferences.instance(context);

        addCheckedAction(R.string.enable_suggestions, R.string.enable_suggestions_desc,
                mPrefs::getSuggestionsEnabled, mPrefs::setSuggestionsEnabled);

        addCheckedAction(R.string.learn_keyboard, R.string.learn_keyboard_desc,
                mPrefs::isLearnKeyboardEnabled, mPrefs::setLearnKeyboardEnabled);

        addNextAction(R.string.clear_learned_words, this::onClearClicked);
    }

    private void onClearClicked() {
        if (mContext == null) {
            return;
        }

        LearningDictionary.instance(mContext).clear();

        MessageHelpers.showMessage(mContext, R.string.clear_learned_words_message);

        popBackStackToGuidedStepSupportFragment(KbSettingsFragment.class, 0);
    }

    @NonNull
    @Override
    public Guidance onCreateGuidance(Bundle savedInstanceState) {
        return createGuidance(R.string.suggestions_settings, R.string.suggestions_settings_desc);
    }
}
