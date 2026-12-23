package ca.jon.checklists;

import android.appwidget.*;
import android.content.*;
import android.view.View;
import android.widget.RemoteViews;
import java.util.List;
import org.json.JSONObject;

/** The Home Screen widget: what is due next, and a + button. */
public class Widget extends AppWidgetProvider {
    private static final int[] ROW = {R.id.r0, R.id.r1, R.id.r2, R.id.r3, R.id.r4, R.id.r5, R.id.r6, R.id.r7}, T = {R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6, R.id.t7}, W = {R.id.w0, R.id.w1, R.id.w2, R.id.w3, R.id.w4, R.id.w5, R.id.w6, R.id.w7};
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { Reminders.run(c); }

    static void draw(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        ComponentName me = new ComponentName(c, Widget.class);
        if (m == null || m.getAppWidgetIds(me).length == 0) return;
        List<JSONObject> all = Tasks.list(Reminders.box(c).getString("list", "[]"));
        long now = System.currentTimeMillis();
        boolean light = Reminders.box(c).getBoolean("light", false);
        int ink = light ? 0xff17191c : 0xffeceef0, dim = light ? 0xff5a626a : 0xff9ba4ac, warn = light ? 0xffb3261e : 0xffffb4a8, today = light ? 0xff1f5fd0 : 0xff8ab4ff, due = 0;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setInt(R.id.box, "setBackgroundResource", light ? R.drawable.card_light : R.drawable.card);
        for (JSONObject x : all) if (x.optString("due").compareTo(Tasks.day(now)) <= 0) due++;
        v.setTextViewText(R.id.head, due == 0 ? "Coming up" : due == 1 ? "1 due today" : due + " due today");
        v.setTextColor(R.id.head, ink); v.setTextColor(R.id.plus, today); v.setTextColor(R.id.none, dim);
        v.setViewVisibility(R.id.none, all.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < ROW.length; i++) {
            v.setViewVisibility(ROW[i], i < all.size() ? View.VISIBLE : View.GONE);
            if (i >= all.size()) continue;
            JSONObject x = all.get(i); String w = Tasks.when(x, now);
            v.setTextViewText(T[i], x.optString("t")); v.setTextColor(T[i], ink);
            v.setTextViewText(W[i], w); v.setTextColor(W[i], w.equals("Overdue") ? warn : w.startsWith("Today") ? today : dim);
            v.setOnClickPendingIntent(ROW[i], Reminders.opens(c, x, "task"));
        }
        v.setOnClickPendingIntent(R.id.head, Reminders.opens(c, null, "calendar"));
        v.setOnClickPendingIntent(R.id.none, Reminders.opens(c, null, "calendar"));
        v.setOnClickPendingIntent(R.id.plus, Reminders.opens(c, null, "add"));
        m.updateAppWidget(me, v);
    }
}
