package com.ssalab.logger.data;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AppText;

/** Persisted collection labels; recognition retains its fixed model classes. */
public final class CollectionActions {
    public static final class Action {
        public final String code, vi, en;
        public Action(String code, String vi, String en) { this.code=code; this.vi=vi; this.en=en; }
        public String title() { return AppText.isEnglish() ? en : vi; }
    }
    private CollectionActions() {}
    public static List<Action> all(Context context) {
        List<Action> result = new ArrayList<>();
        for (ActivityPresentation.Item item : ActivityPresentation.activities())
            result.add(new Action(item.label, item.title, AppText.english(item.title)));
        try {
            JSONArray saved = new JSONArray(context.getSharedPreferences("collection_actions", 0).getString("items", "[]"));
            for (int i=0; i<saved.length(); i++) {
                JSONObject a=saved.getJSONObject(i);
                result.add(new Action(a.getString("code"),a.getString("vi"),a.getString("en")));
            }
        } catch (Exception ignored) {}
        for (Action action:result) AppText.registerActionTitle(action.vi,action.en);
        return result;
    }
    public static boolean contains(Context context, String code) {
        for (Action a:all(context)) if (a.code.equals(code)) return true;
        return false;
    }
    public static String canonicalTitle(Context context, String code) {
        for (Action a:all(context)) if (a.code.equals(code)) return a.vi;
        return code;
    }
    public static String title(Context context, String code) {
        for (Action a:all(context)) if (a.code.equals(code)) return a.title();
        return code;
    }
    public static boolean add(Context context, String code, String vi, String en) {
        if (!CollectionActionCode.isNewCode(code) || vi.isEmpty() || en.isEmpty()) return false;
        for (Action a:all(context))
            if (a.code.equalsIgnoreCase(code) || a.vi.equalsIgnoreCase(vi) || a.en.equalsIgnoreCase(en)) return false;
        try {
            android.content.SharedPreferences preferences=context.getSharedPreferences("collection_actions",0);
            JSONArray saved=new JSONArray(preferences.getString("items","[]"));
            JSONObject a=new JSONObject();a.put("code",code);a.put("vi",vi);a.put("en",en);saved.put(a);
            return preferences.edit().putString("items",saved.toString()).commit();
        } catch (Exception e) { return false; }
    }
}
