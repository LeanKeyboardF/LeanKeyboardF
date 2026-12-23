package com.EdS.LeanKeyboardF.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Replaces the old "suggestions" (which only ever worked for email domains,
 * or if the target app happened to provide its own completions - i.e.
 * almost never) with a personal dictionary the keyboard builds from what
 * the user actually types.
 *
 * Two things are learned as the user types:
 * - word frequency: how many times each word has been typed, used to rank
 *   completions while a word is being typed (prefix match)
 * - bigrams: for each word, which word most often follows it, used to
 *   suggest the next word right after finishing one (a lightweight,
 *   scoped form of "sentence" prediction - it predicts one likely next
 *   word at a time, built up from real usage, rather than storing whole
 *   sentences verbatim)
 *
 * Both are capped and pruned (lowest-frequency entries dropped first) so
 * storage can't grow without bound.
 */
public class LearningDictionary {
    private static final String PREFS_NAME = "learning_dictionary";
    private static final String KEY_WORDS = "words";
    private static final String KEY_BIGRAMS = "bigrams";
    private static final int MAX_WORDS = 1000;
    private static final int MAX_BIGRAM_KEYS = 500;
    private static final int MAX_BIGRAM_TARGETS_PER_KEY = 20;
    private static final int MIN_WORD_LENGTH = 2;
    private static final int MAX_WORD_LENGTH = 40;

    private static LearningDictionary sInstance;
    private final SharedPreferences mPrefs;
    private final SharedPreferences mSettingsPrefs;

    // The whole words/bigrams JSON used to be re-parsed from SharedPreferences
    // on EVERY keystroke (suggestions) and every learned word (a full
    // serialize+write per space). With the caps above that is tens of KB of
    // JSON churn on the IME thread per character - visible typing lag once
    // the dictionary grows. Keep the parsed objects in memory instead and
    // flush to disk debounced; a crash loses at most the last ~500 ms of
    // learned words, which is harmless for a suggestion dictionary.
    private JSONObject mWordsJson;
    private JSONObject mBigramsJson;
    private boolean mDirty;
    private final Handler mFlushHandler = new Handler(Looper.getMainLooper());
    private final Runnable mFlushRunnable = this::flushToDisk;
    private static final long FLUSH_DELAY_MS = 500;

    public static synchronized LearningDictionary instance(Context context) {
        if (sInstance == null) {
            sInstance = new LearningDictionary(context.getApplicationContext());
        }
        return sInstance;
    }

    private LearningDictionary(Context context) {
        Context appContext = context.getApplicationContext();
        mPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        mSettingsPrefs = PreferenceManager.getDefaultSharedPreferences(appContext);
    }

    // List.sort() and Comparator.comparingInt() only exist from Android 7
    // (API 24) - on Android 4-6 they throw NoSuchMethodError the first time
    // a suggestion is computed, which kills the keyboard service. With
    // "Legacy Android mode" on, sort with Collections.sort() instead. With
    // it off, this is the same code as before.
    private void sortByValue(List<Map.Entry<String, Integer>> entries, boolean descending) {
        if (mSettingsPrefs.getBoolean(LeanKeyPreferences.LEGACY_ANDROID_COMPAT_ENABLED, false)) {
            LegacyCompat.sortEntriesByValue(entries, descending);
        } else if (descending) {
            entries.sort((a, b) -> b.getValue() - a.getValue());
        } else {
            entries.sort(Comparator.comparingInt(Map.Entry::getValue));
        }
    }

    public synchronized void learnWord(String word) {
        if (word == null) {
            return;
        }

        word = word.trim().toLowerCase(Locale.ROOT);
        if (word.length() < MIN_WORD_LENGTH || word.length() > MAX_WORD_LENGTH) {
            return;
        }

        if (!containsLetter(word)) {
            return;
        }

        JSONObject words = wordsJson();
        try {
            words.put(word, words.optInt(word, 0) + 1);
        } catch (JSONException e) {
            resetWords();
            return;
        }

        if (words.length() > MAX_WORDS) {
            try {
                pruneLowestFrequency(words, MAX_WORDS);
            } catch (JSONException e) {
                resetWords();
                return;
            }
        }

        scheduleFlush();
    }

    private boolean containsLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean isValidWord(String word) {
        return word.length() >= MIN_WORD_LENGTH
                && word.length() <= MAX_WORD_LENGTH
                && containsLetter(word);
    }

    public synchronized void learnBigram(String prevWord, String nextWord) {
        if (prevWord == null || nextWord == null) {
            return;
        }

        prevWord = prevWord.trim().toLowerCase(Locale.ROOT);
        nextWord = nextWord.trim().toLowerCase(Locale.ROOT);
        if (!isValidWord(prevWord) || !isValidWord(nextWord)) {
            return;
        }

        JSONObject bigrams = bigramsJson();
        JSONObject targets = bigrams.optJSONObject(prevWord);
        if (targets == null) {
            targets = new JSONObject();
        }

        try {
            targets.put(nextWord, targets.optInt(nextWord, 0) + 1);

            if (targets.length() > MAX_BIGRAM_TARGETS_PER_KEY) {
                pruneLowestFrequency(targets, MAX_BIGRAM_TARGETS_PER_KEY);
            }

            bigrams.put(prevWord, targets);

            if (bigrams.length() > MAX_BIGRAM_KEYS) {
                pruneLowestFrequencyBigramKeys(bigrams, MAX_BIGRAM_KEYS);
            }
        } catch (JSONException e) {
            resetBigrams();
            return;
        }

        scheduleFlush();
    }

    // Ranked (highest frequency first) words starting with prefix - used
    // while a word is being typed.
    public synchronized List<String> getPrefixSuggestions(String prefix, int max) {
        List<String> result = new ArrayList<>();
        if (prefix == null || prefix.isEmpty()) {
            return result;
        }

        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);

        JSONObject words = wordsJson();
        List<Map.Entry<String, Integer>> matches = new ArrayList<>();
        Iterator<String> keys = words.keys();
        while (keys.hasNext()) {
            String word = keys.next();
            if (!word.equalsIgnoreCase(prefix) && word.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                matches.add(new AbstractMap.SimpleEntry<>(word, words.optInt(word, 0)));
            }
        }

        sortByValue(matches, true);
        for (int i = 0; i < Math.min(max, matches.size()); i++) {
            result.add(matches.get(i).getKey());
        }

        return result;
    }

    // Ranked (highest frequency first) words that have followed prevWord
    // before - used right after finishing a word, before the next one is
    // typed.
    public synchronized List<String> getNextWordSuggestions(String prevWord, int max) {
        List<String> result = new ArrayList<>();
        if (prevWord == null || prevWord.isEmpty()) {
            return result;
        }

        prevWord = prevWord.trim().toLowerCase(Locale.ROOT);

        JSONObject bigrams = bigramsJson();
        JSONObject targets = bigrams.optJSONObject(prevWord);
        if (targets == null) {
            return result;
        }

        List<Map.Entry<String, Integer>> matches = new ArrayList<>();
        Iterator<String> keys = targets.keys();
        while (keys.hasNext()) {
            String word = keys.next();
            matches.add(new AbstractMap.SimpleEntry<>(word, targets.optInt(word, 0)));
        }

        sortByValue(matches, true);
        for (int i = 0; i < Math.min(max, matches.size()); i++) {
            result.add(matches.get(i).getKey());
        }

        return result;
    }

    public synchronized void clear() {
        mFlushHandler.removeCallbacks(mFlushRunnable);
        mWordsJson = null;
        mBigramsJson = null;
        mDirty = false;
        mPrefs.edit().clear().apply();
    }

    /**
     * Writes pending learning changes right now and cancels the debounced
     * timer. Called when the keyboard hides or the service is destroyed, so
     * words learned in the last half second before a process kill are kept.
     */
    public synchronized void flush() {
        mFlushHandler.removeCallbacks(mFlushRunnable);
        flushToDisk();
    }

    // Parsed-once caches. A corrupt stored value resets that section and
    // starts from an empty object, same as the old catch-and-reset did.
    private JSONObject wordsJson() {
        if (mWordsJson == null) {
            mWordsJson = loadJson(KEY_WORDS);
        }
        return mWordsJson;
    }

    private JSONObject bigramsJson() {
        if (mBigramsJson == null) {
            mBigramsJson = loadJson(KEY_BIGRAMS);
        }
        return mBigramsJson;
    }

    private JSONObject loadJson(String key) {
        try {
            return new JSONObject(mPrefs.getString(key, "{}"));
        } catch (JSONException e) {
            mPrefs.edit().remove(key).apply();
            return new JSONObject();
        }
    }

    private void scheduleFlush() {
        mDirty = true;
        mFlushHandler.removeCallbacks(mFlushRunnable);
        mFlushHandler.postDelayed(mFlushRunnable, FLUSH_DELAY_MS);
    }

    private synchronized void flushToDisk() {
        if (!mDirty) {
            return;
        }
        mDirty = false;

        SharedPreferences.Editor editor = mPrefs.edit();
        if (mWordsJson != null) {
            editor.putString(KEY_WORDS, mWordsJson.toString());
        }
        if (mBigramsJson != null) {
            editor.putString(KEY_BIGRAMS, mBigramsJson.toString());
        }
        editor.apply();
    }

    private void resetWords() {
        mPrefs.edit().remove(KEY_WORDS).apply();
        mWordsJson = null;
    }

    private void resetBigrams() {
        mPrefs.edit().remove(KEY_BIGRAMS).apply();
        mBigramsJson = null;
    }

    private void pruneLowestFrequency(JSONObject map, int maxSize) throws JSONException {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>();
        Iterator<String> keys = map.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            entries.add(new AbstractMap.SimpleEntry<>(key, map.optInt(key, 0)));
        }

        sortByValue(entries, false);

        int toRemove = entries.size() - maxSize;
        for (int i = 0; i < toRemove; i++) {
            map.remove(entries.get(i).getKey());
        }
    }

    private void pruneLowestFrequencyBigramKeys(JSONObject bigrams, int maxSize) throws JSONException {
        List<Map.Entry<String, Integer>> keyTotals = new ArrayList<>();
        Iterator<String> keys = bigrams.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject targets = bigrams.optJSONObject(key);
            int total = 0;
            if (targets != null) {
                Iterator<String> targetKeys = targets.keys();
                while (targetKeys.hasNext()) {
                    total += targets.optInt(targetKeys.next(), 0);
                }
            }
            keyTotals.add(new AbstractMap.SimpleEntry<>(key, total));
        }

        sortByValue(keyTotals, false);

        int toRemove = keyTotals.size() - maxSize;
        for (int i = 0; i < toRemove; i++) {
            bigrams.remove(keyTotals.get(i).getKey());
        }
    }
}
