package com.EdS.LeanKeyboardF.fragments.settings;

import android.content.Context;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.leanback.widget.GuidanceStylist.Guidance;
import com.EdS.LeanKeyboardF.utils.LeanKeyPreferences;
import com.EdS.LeanKeyboardF.R;

public class KbThemeFragment extends BaseSettingsFragment {
    private Context mContext;

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        mContext = context;

        initRadioItems();
    }

    @NonNull
    @Override
    public Guidance onCreateGuidance(Bundle savedInstanceState) {
        return createGuidance(R.string.kb_theme, R.string.kb_theme_desc);
    }

    private void initRadioItems() {
        String[] themes = mContext.getResources().getStringArray(R.array.keyboard_themes);

        LeanKeyPreferences prefs = LeanKeyPreferences.instance(mContext);
        String currentTheme = prefs.getCurrentTheme();

        for (String theme : themes) {
            String[] split = theme.split("\\|");
            if (split.length < 2) {
                continue;
            }
            String themeName = split[0];
            String themeId = split[1];
            addRadioAction(themeName, () -> currentTheme.equals(themeId), (checked) -> prefs.setCurrentTheme(themeId));
        }
    }
}
