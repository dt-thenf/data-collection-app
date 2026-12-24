package com.ssalab.logger.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AppText;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes8.dex */
public final class CollectionActions {

    public static final class Action {
        public final String code;
        public final String en;
        public final String vi;

        public Action(String str, String str2, String str3) {
            this.code = str;
            this.vi = str2;
            this.en = str3;
        }

        public String title() {
            return AppText.isEnglish() ? this.en : this.vi;
        }
    }

    private CollectionActions() {
    }

    public static boolean add(Context context, String str, String str2, String str3) {
        if (!CollectionActionCode.isNewCode(str) || str2.isEmpty() || str3.isEmpty()) {
            return false;
        }
        for (Action action : all(context)) {
            if (action.code.equalsIgnoreCase(str) || action.vi.equalsIgnoreCase(str2) || action.en.equalsIgnoreCase(str3)) {
                return false;
            }
        }
        try {
            SharedPreferences sharedPreferences = context.getSharedPreferences("collection_actions", 0);
            JSONArray jSONArray = new JSONArray(sharedPreferences.getString("items", "[]"));
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("code", str);
            jSONObject.put("vi", str2);
            jSONObject.put("en", str3);
            jSONArray.put(jSONObject);
            return sharedPreferences.edit().putString("items", jSONArray.toString()).commit();
        } catch (Exception e) {
            return false;
        }
    }

    public static List<Action> all(Context context) {
        ArrayList<Action> arrayList = new ArrayList();
        for (ActivityPresentation.Item item : ActivityPresentation.activities()) {
            arrayList.add(new Action(item.label, item.title, AppText.english(item.title)));
        }
        try {
            JSONArray jSONArray = new JSONArray(context.getSharedPreferences("collection_actions", 0).getString("items", "[]"));
            for (int i = 0; i < jSONArray.length(); i++) {
                JSONObject jSONObject = jSONArray.getJSONObject(i);
                arrayList.add(new Action(jSONObject.getString("code"), jSONObject.getString("vi"), jSONObject.getString("en")));
            }
        } catch (Exception e) {
        }
        for (Action action : arrayList) {
            AppText.registerActionTitle(action.vi, action.en);
        }
        return arrayList;
    }

    public static String canonicalTitle(Context context, String str) {
        for (Action action : all(context)) {
            if (action.code.equals(str)) {
                return action.vi;
            }
        }
        return str;
    }

    public static boolean contains(Context context, String str) {
        Iterator<Action> it = all(context).iterator();
        while (it.hasNext()) {
            if (it.next().code.equals(str)) {
                return true;
            }
        }
        return false;
    }

    public static String title(Context context, String str) {
        for (Action action : all(context)) {
            if (action.code.equals(str)) {
                return action.title();
            }
        }
        return str;
    }
}
