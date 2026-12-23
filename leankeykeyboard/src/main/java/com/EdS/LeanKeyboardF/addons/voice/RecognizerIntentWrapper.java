package com.EdS.LeanKeyboardF.addons.voice;

import android.content.Context;
import android.content.Intent;

public class RecognizerIntentWrapper {
    private final Context mContext;
    private RecognizerCallback mCallback;

    public RecognizerIntentWrapper(Context context) {
        mContext = context;
    }

    public void setListener(RecognizerCallback callback) {
        mCallback = callback;
    }

    /**
     * Drops the listener and the pending static callback, so a destroyed
     * keyboard does not receive the result of a voice activity still open.
     */
    public void clearListener() {
        if (mCallback != null && RecognizerIntentActivity.sCallback == mCallback) {
            RecognizerIntentActivity.sCallback = null;
        }
        mCallback = null;
    }

    public void startListening() {
        if (mCallback != null) {
            RecognizerIntentActivity.sCallback = mCallback;
            Intent intent = new Intent(mContext, RecognizerIntentActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            mContext.startActivity(intent);
        }
    }
}
