package ca.jon.checklists;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.net.Uri;
import android.util.Log;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Rings reminders and keeps the widget current. One alarm is set at a time, for the next thing due. */
public class Reminders extends BroadcastReceiver {
    static final String CHANNEL = "reminders", SNOOZE = "ca.jon.checklists.SNOOZE";
    private static final int IMMUTABLE = 0x04000000;

    static SharedPreferences box(Context c) { return c.getSharedPreferences("tasks", 0); }

    /** Called by the page with every dated task; wait means it still has changes to send. */
    static synchronized void data(Context c, String json, boolean wait) {
        box(c).edit().putString("list", json).putBoolean("wait", wait).commit();
        run(c);
    }
    static synchronized void auth(Context c, String json) {
        if (json == null || json.isEmpty()) {
            manager(c).cancelAll(); jobs(c).cancel(1);
            box(c).edit().remove("auth").remove("list").remove("snoozed").remove("shown").remove("wait").commit();
            run(c); return;
        }
        box(c).edit().putString("auth", json).commit();
        jobs(c).schedule(new JobInfo.Builder(1, new ComponentName(c, Sync.class)).setPeriodic(30 * 60000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    /** Rings what has come due since the last run, clears what is finished, and sets the next alarm. */
    static synchronized void run(Context c) {
        try {
            SharedPreferences b = box(c);
            long now = System.currentTimeMillis(), since = Math.max(b.getLong("since", now), now - 86400000L);
            List<JSONObject> all = Tasks.list(b.getString("list", "[]"));
            Map<String, JSONObject> by = new HashMap<String, JSONObject>();
            for (JSONObject x : all) by.put(Tasks.key(x), x);
            Set<String> shown = new HashSet<String>(b.getStringSet("shown", new HashSet<String>()));
            // A task that was ticked, or moved to another time, no longer needs its notification.
            for (Iterator<String> i = shown.iterator(); i.hasNext();) {
                String[] s = i.next().split("\\|", 2); JSONObject x = by.get(s[0]);
                if (x == null || !(x.optString("due") + x.optString("at")).equals(s[1])) { manager(c).cancel(s[0], 1); i.remove(); }
            }
            List<JSONObject> ring = Tasks.ringing(all, since, now);
            JSONObject snoozed = new JSONObject(b.getString("snoozed", "{}")), keep = new JSONObject();
            long next = Tasks.next(all, now);
            for (Iterator<String> i = snoozed.keys(); i.hasNext();) {
                String k = i.next(); long t = snoozed.getLong(k); JSONObject x = by.get(k);
                if (x == null) continue;
                if (t <= now) { if (!ring.contains(x)) ring.add(x); } else { keep.put(k, t); next = Math.min(next, t); }
            }
            for (JSONObject x : ring) { notify(c, x, now); shown.add(Tasks.key(x) + "|" + x.optString("due") + x.optString("at")); }
            b.edit().putLong("since", now).putStringSet("shown", shown).putString("snoozed", keep.toString()).commit();
            alarm(c, next);
        } catch (Exception e) { Log.e("checklists", "reminders", e); }
        try { Widget.draw(c); } catch (Exception e) { Log.e("checklists", "widget", e); }
    }

    private static void alarm(Context c, long at) {
        AlarmManager m = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = PendingIntent.getBroadcast(c, 1, new Intent(c, Reminders.class).setAction("ca.jon.checklists.RING"), PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE);
        try { m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); } catch (SecurityException e) { m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); }
    }
    static PendingIntent opens(Context c, JSONObject x, String what) {
        Intent i = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse("checklists://" + what + "/" + (x == null ? "" : Uri.encode(Tasks.key(x))))).putExtra("go", what);
        if (x != null) i.putExtra("l", x.optString("l")).putExtra("i", x.optString("i"));
        return PendingIntent.getActivity(c, 0, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE);
    }
    private static void notify(Context c, JSONObject x, long now) throws Exception {
        channel(c);
        String k = Tasks.key(x);
        Intent s = new Intent(c, Reminders.class).setAction(SNOOZE).setData(Uri.parse("checklists://snooze/" + Uri.encode(k))).putExtra("k", k);
        // The channel version of this constructor is newer than the SDK this is built with.
        Notification.Builder n = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, CHANNEL);
        n.setSmallIcon(R.drawable.bell).setContentTitle(x.optString("t")).setContentText(Tasks.when(x, now) + (x.optString("ln").isEmpty() ? "" : " · " + x.optString("ln")))
            .setStyle(new Notification.BigTextStyle().bigText(Tasks.when(x, now) + (x.optString("ln").isEmpty() ? "" : " · " + x.optString("ln"))))
            .setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(opens(c, x, "task"))
            .addAction(new Notification.Action.Builder(null, "Remind me in 1 hour", PendingIntent.getBroadcast(c, 0, s, PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE)).build());
        manager(c).notify(k, 1, n.build());
    }
    static void channel(Context c) throws Exception {
        Class<?> k = Class.forName("android.app.NotificationChannel");
        Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(CHANNEL, "Reminders", 4);
        NotificationManager.class.getMethod("createNotificationChannel", k).invoke(manager(c), ch);
    }
    static boolean allowed(Context c) {
        try { return (Boolean) NotificationManager.class.getMethod("areNotificationsEnabled").invoke(manager(c)); } catch (Exception e) { return true; }
    }
    static NotificationManager manager(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }
    private static JobScheduler jobs(Context c) { return (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE); }

    /** The alarm, the snooze button, a restart of the phone, an app update, or a clock change. */
    @Override public void onReceive(Context c, Intent i) {
        String k = i.getStringExtra("k");
        if (SNOOZE.equals(i.getAction()) && k != null) synchronized (Reminders.class) {
            try { JSONObject s = new JSONObject(box(c).getString("snoozed", "{}")); box(c).edit().putString("snoozed", s.put(k, System.currentTimeMillis() + 3600000L).toString()).commit(); } catch (Exception ignored) { }
            manager(c).cancel(k, 1);
        }
        run(c);
    }

    /** Every half hour or so, when the phone allows it: picks up changes made on other devices. */
    public static class Sync extends JobService {
        @Override public boolean onStartJob(final JobParameters p) {
            final Context c = getApplicationContext();
            final SharedPreferences b = box(c);
            final String a = b.getString("auth", ""), was = b.getString("list", "[]");
            // Changes still waiting on this phone are newer than what Firebase has.
            if (a.isEmpty() || b.getBoolean("wait", false)) return false;
            new Thread(new Runnable() { public void run() {
                boolean again = false;
                try {
                    JSONArray l = Tasks.fetch(new JSONObject(a));
                    synchronized (Reminders.class) { if (a.equals(b.getString("auth", "")) && was.equals(b.getString("list", "[]"))) data(c, l.toString(), false); }
                } catch (Exception e) { Log.i("checklists", "background sync: " + e); }
                jobFinished(p, again);
            } }).start();
            return true;
        }
        @Override public boolean onStopJob(JobParameters p) { return false; }
    }
}
