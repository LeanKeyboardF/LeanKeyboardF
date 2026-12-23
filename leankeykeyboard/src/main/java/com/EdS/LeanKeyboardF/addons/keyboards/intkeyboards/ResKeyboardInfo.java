package com.EdS.LeanKeyboardF.addons.keyboards.intkeyboards;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import androidx.annotation.NonNull;
import com.EdS.LeanKeyboardF.addons.keyboards.KeyboardInfo;
import com.EdS.LeanKeyboardF.R;

import java.util.ArrayList;
import java.util.List;

public class ResKeyboardInfo implements KeyboardInfo {
    private static boolean sNeedUpdate;
    private boolean mEnabled;
    private String mLangCode;
    private String mLangName;
    private boolean mIsAzerty;
    private boolean mIsAbc;

    public static List<KeyboardInfo> getAllKeyboardInfos(Context ctx) {
        List<KeyboardInfo> result = new ArrayList<>();
        String[] langs = ctx.getResources().getStringArray(R.array.additional_languages);
        for (final String langPair : langs) {
            String[] pairs = langPair.split("\\|");
            if (pairs.length < 2) {
                continue;
            }
            final String langName = pairs[0];
            final String langCode = pairs[1];
            final boolean isAzerty = pairs.length >= 3 && "azerty".equals(pairs[2]);
            final boolean isAbc = pairs.length >= 3 && "abc".equals(pairs[2]);
            KeyboardInfo info = new ResKeyboardInfo();
            info.setLangName(langName);
            info.setLangCode(langCode);
            info.setIsAzerty(isAzerty);
            info.setIsAbc(isAbc);
            // sync with prefs
            syncWithPrefs(ctx, info);
            result.add(info);
        }
        return result;
    }

    public static void updateAllKeyboardInfos(Context ctx, List<KeyboardInfo> infos) {
        for (KeyboardInfo info : infos) {
            // update prefs
            updatePrefs(ctx, info);
        }
        sNeedUpdate = true;
    }

    private static void syncWithPrefs(Context ctx, KeyboardInfo info) {
        final SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(ctx);
        final boolean kbdEnabled = sharedPreferences.getBoolean(info.toString(), false);
        info.setEnabled(kbdEnabled);
    }

    private static void updatePrefs(Context ctx, KeyboardInfo info) {
        final SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(ctx);

        final SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putBoolean(info.toString(), info.isEnabled());
        editor.apply();
    }

    // Read-and-clear: the flag must survive getAllKeyboardInfos() calls
    // made by the settings UI (KeyboardInfoAdapter), otherwise opening the
    // layout list after toggling a keyboard would eat the "reload needed"
    // signal before KeyboardManager ever saw it.
    public static boolean needUpdate() {
        boolean result = sNeedUpdate;
        sNeedUpdate = false;
        return result;
    }

    @Override
    public boolean isEnabled() {
        return mEnabled;
    }

    @Override
    public String getLangCode() {
        return mLangCode;
    }

    @Override
    public String getLangName() {
        return mLangName;
    }

    @Override
    public void setLangName(String langName) {
        mLangName = langName;
    }

    @Override
    public void setLangCode(String langCode) {
        mLangCode = langCode;
    }

    @Override
    public void setEnabled(boolean enabled) {
        mEnabled = enabled;
    }

    @Override
    public boolean isAzerty() {
        return mIsAzerty;
    }

    @Override
    public void setIsAzerty(boolean isAzerty) {
        mIsAzerty = isAzerty;
    }

    @Override
    public boolean isAbc() {
        return mIsAbc;
    }

    @Override
    public void setIsAbc(boolean isAbc) {
        mIsAbc = isAbc;
    }

    @NonNull
    @Override
    public String toString() {
        // NOTE: kept in the original format (without IsAbc) on purpose - this string is used
        // as the SharedPreferences key for the "enabled" flag, so changing it here would reset
        // the enabled/disabled state that users already saved for existing keyboards.
        return String.format("{Name: %s, Code: %s, IsAzerty: %b}", mLangName, mLangCode, mIsAzerty);
    }
}
