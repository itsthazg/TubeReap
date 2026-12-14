package com.tubereap.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bilingual copy for the native UI. The strings live in
 * {@code assets/strings.json}, generated from the web app's STR table, so the
 * APK and the browser use the same English/Vietnamese wording.
 */
public final class Lang {
    private final JSONObject dictionary;
    private final JSONObject fallback;
    public final String code;

    public Lang(Context context, String language) {
        code = "vi".equals(language) ? "vi" : "en";
        JSONObject root = load(context);
        dictionary = root.optJSONObject(code);
        fallback = root.optJSONObject("en");
    }

    private static JSONObject load(Context context) {
        try (InputStream input = context.getAssets().open("strings.json")) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception error) {
            return new JSONObject();
        }
    }

    /** Scalar string, falling back to English and finally to the key. */
    public String s(String key) {
        if (dictionary != null && dictionary.has(key)) {
            String value = dictionary.optString(key, null);
            if (value != null) {
                return value;
            }
        }
        if (fallback != null && fallback.has(key)) {
            String value = fallback.optString(key, null);
            if (value != null) {
                return value;
            }
        }
        return key;
    }

    /**
     * Array of [heading, body] pairs used by the legal dialogs, steps, feature
     * cards and FAQ. Items that do not have exactly two strings are skipped.
     */
    public List<String[]> pairs(String key) {
        JSONArray array = array(dictionary, key);
        if (array == null) {
            array = array(fallback, key);
        }
        if (array == null) {
            return Collections.emptyList();
        }
        List<String[]> result = new ArrayList<String[]>();
        for (int i = 0; i < array.length(); i++) {
            JSONArray item = array.optJSONArray(i);
            if (item == null || item.length() < 2) {
                continue;
            }
            result.add(new String[]{item.optString(0, ""), item.optString(1, "")});
        }
        return result;
    }

    private static JSONArray array(JSONObject object, String key) {
        return object == null ? null : object.optJSONArray(key);
    }
}
