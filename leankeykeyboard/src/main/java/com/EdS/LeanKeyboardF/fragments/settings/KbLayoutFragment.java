package com.EdS.LeanKeyboardF.fragments.settings;

import android.content.Context;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.leanback.widget.GuidanceStylist.Guidance;
import com.EdS.LeanKeyboardF.addons.keyboards.intkeyboards.KeyboardInfoAdapter;
import com.EdS.LeanKeyboardF.addons.keyboards.intkeyboards.CheckedSource;
import com.EdS.LeanKeyboardF.addons.keyboards.intkeyboards.CheckedSource.CheckedItem;
import com.EdS.LeanKeyboardF.R;

public class KbLayoutFragment extends BaseSettingsFragment {
    private Context mContext;

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        mContext = context;

        initCheckedItems();
    }

    @NonNull
    @Override
    public Guidance onCreateGuidance(Bundle savedInstanceState) {
        return createGuidance(R.string.kb_layout, R.string.kb_layout_desc);
    }

    private void initCheckedItems() {
        if (mContext == null) {
            return;
        }
        CheckedSource source = new KeyboardInfoAdapter(mContext);
        for (CheckedItem item : source.getItems()) {
            addCheckedAction(item.getTitle(), item::getChecked, item::onClick);
        }
    }
}
