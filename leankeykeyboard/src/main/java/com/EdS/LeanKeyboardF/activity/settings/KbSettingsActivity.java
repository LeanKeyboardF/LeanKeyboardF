package com.EdS.LeanKeyboardF.activity.settings;

import android.content.Intent;
import android.os.Bundle;
import androidx.fragment.app.FragmentActivity;
import androidx.leanback.app.GuidedStepSupportFragment;
import com.EdS.LeanKeyboardF.fragments.settings.KbSettingsFragment;
import com.EdS.LeanKeyboardF.receiver.RestartServiceReceiver;

public class KbSettingsActivity extends FragmentActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        GuidedStepSupportFragment.addAsRoot(this, new KbSettingsFragment(), android.R.id.content);
    }

    @Override
    protected void onStop() {
        super.onStop();

        // A configuration change (rotation, multi-window) is not a settings
        // change - restarting the IME service for it just flickers the
        // keyboard for no reason.
        if (isChangingConfigurations()) {
            return;
        }

        // restart kbd service
        Intent intent = new Intent(this, RestartServiceReceiver.class);
        intent.setAction(RestartServiceReceiver.ACTION_RESTART_SERVICE);
        sendBroadcast(intent);
    }
}
