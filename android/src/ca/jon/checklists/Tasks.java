package ca.jon.checklists;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** The tasks that have a date: {l: list id, i: task id, t: text, due: 2026-12-30, at: 09:00 or "", ln: list name}. No Android code in here. */
final class Tasks {
    static String TOKEN = "https://securetoken.googleapis.com/v1/token", DB = "https://firestore.googleapis.com/v1/";
    private Tasks() { }

    static String key(JSONObject x) { return x.optString("l") + "/" + x.optString("i"); }

    /** When this task rings, or 0 if it has no time. */
    static long time(JSONObject x) {
        if (x.optString("at").isEmpty()) return 0;
        try { return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(x.optString("due") + " " + x.optString("at")).getTime(); } catch (Exception e) { return 0; }
    }
    static List<JSONObject> list(String json) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        try { JSONArray a = new JSONArray(json); for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i)); } catch (Exception ignored) { }
        return out;
    }
    /** Tasks whose time passed after "since" and up to now. */
    static List<JSONObject> ringing(List<JSONObject> all, long since, long now) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        for (JSONObject x : all) { long t = time(x); if (t > since && t <= now) out.add(x); }
        return out;
    }
    /** The next moment there is something to do: a reminder, or just after midnight to refresh the widget. */
    static long next(List<JSONObject> all, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now); c.add(Calendar.DATE, 1); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 1); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        long n = c.getTimeInMillis();
        for (JSONObject x : all) { long t = time(x); if (t > now && t < n) n = t; }
        return n;
    }
    static String day(long now) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(now)); }
    static String when(JSONObject x, long now) {
        String due = x.optString("due"), at = x.optString("at"), s;
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(now); c.add(Calendar.DATE, 1);
        if (due.compareTo(day(now)) < 0) s = "Overdue";
        else if (due.equals(day(now))) s = "Today";
        else if (due.equals(day(c.getTimeInMillis()))) s = "Tomorrow";
        else try { s = new SimpleDateFormat("EEE, MMM d", Locale.CANADA).format(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(due)); } catch (Exception e) { s = due; }
        if (at.isEmpty() || s.equals("Overdue")) return s;
        try { String[] p = at.split(":"); int h = Integer.parseInt(p[0]); return s + ", " + (h % 12 == 0 ? 12 : h % 12) + (p[1].equals("00") ? "" : ":" + p[1]) + (h < 12 ? " am" : " pm"); } catch (Exception e) { return s; }
    }

    /** Reads the dated tasks straight from Firebase, so a reminder set on the PC also rings here. */
    static JSONArray fetch(JSONObject auth) throws Exception {
        String id = new JSONObject(http(TOKEN + "?key=" + enc(auth.getString("key")), "grant_type=refresh_token&refresh_token=" + enc(auth.getString("token")), "application/x-www-form-urlencoded", null)).getString("id_token");
        String uid = auth.getString("uid"), root = DB + "projects/" + enc(auth.getString("project")) + "/databases/(default)/documents";
        List<JSONObject> out = new ArrayList<JSONObject>();
        String page = "";
        do {
            JSONObject r = new JSONObject(http(root + "/users/" + enc(uid) + "/lists?pageSize=100" + (page.isEmpty() ? "" : "&pageToken=" + enc(page)), null, null, id));
            JSONArray d = r.optJSONArray("documents");
            for (int i = 0; d != null && i < d.length(); i++) dated(d.getJSONObject(i), out);
            page = r.optString("nextPageToken");
        } while (!page.isEmpty());
        try {
            JSONArray d = new JSONArray(http(root + ":runQuery", "{\"structuredQuery\":{\"from\":[{\"collectionId\":\"shared\"}],\"where\":{\"fieldFilter\":{\"field\":{\"fieldPath\":\"ids\"},\"op\":\"ARRAY_CONTAINS\",\"value\":{\"stringValue\":" + JSONObject.quote(uid) + "}}}}}", "application/json", id));
            for (int i = 0; i < d.length(); i++) if (d.getJSONObject(i).has("document")) dated(d.getJSONObject(i).getJSONObject("document"), out);
        } catch (Refused noSharing) { }
        Collections.sort(out, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) { return sort(a).compareTo(sort(b)); }
        });
        return new JSONArray(out);
    }
    private static String sort(JSONObject x) { return x.optString("due") + (x.optString("at").isEmpty() ? "99" : x.optString("at")); }
    private static void dated(JSONObject doc, List<JSONObject> out) throws Exception {
        String name = doc.getString("name"), list = name.substring(name.lastIndexOf('/') + 1);
        JSONObject f = doc.optJSONObject("fields"), items = f == null || f.optJSONObject("items") == null ? null : f.getJSONObject("items").optJSONObject("mapValue");
        items = items == null ? null : items.optJSONObject("fields");
        if (items == null) return;
        for (Iterator<String> k = items.keys(); k.hasNext();) {
            String id = k.next();
            JSONObject m = items.getJSONObject(id).optJSONObject("mapValue"), v = m == null ? null : m.optJSONObject("fields");
            if (v == null || text(v, "due").isEmpty() || (v.optJSONObject("d") != null && v.getJSONObject("d").optBoolean("booleanValue"))) continue;
            out.add(new JSONObject().put("l", list).put("i", id).put("t", text(v, "t")).put("due", text(v, "due")).put("at", text(v, "at")).put("ln", text(f, "name")));
        }
    }
    private static String text(JSONObject v, String k) { return v.optJSONObject(k) == null ? "" : v.optJSONObject(k).optString("stringValue"); }
    private static String enc(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }
    static final class Refused extends IOException { final int code; Refused(int c) { super("HTTP " + c); code = c; } }
    private static String http(String url, String body, String type, String token) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(15000); c.setReadTimeout(20000);
            if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) { c.setDoOutput(true); c.setRequestProperty("Content-Type", type); OutputStream o = c.getOutputStream(); o.write(body.getBytes("UTF-8")); o.close(); }
            if (c.getResponseCode() != 200) throw new Refused(c.getResponseCode());
            InputStream in = c.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] q = new byte[16384];
            for (int n; (n = in.read(q)) > 0;) { b.write(q, 0, n); if (b.size() > 20000000) throw new IOException("too big"); }
            return b.toString("UTF-8");
        } finally { c.disconnect(); }
    }
}
