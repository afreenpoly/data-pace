package in.afreen.datapace;

import android.app.AppOpsManager;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.RemoteException;

import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

final class Tracker {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("datapace", Context.MODE_PRIVATE);
    }

    static Plan plan(Context context) {
        String raw = prefs(context).getString("plan", null);
        if (raw == null) return null;
        try { return Plan.decode(raw); }
        catch (RuntimeException corrupt) { return null; }
    }

    static synchronized void save(Context context, Plan plan) {
        prefs(context).edit().putString("plan", plan.encode()).apply();
    }

    static void load(Context context, Consumer<Reading> callback) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            Plan saved = plan(app);
            Reading response = Reading.read(saved, Instant.now(), () -> allowed(app),
                    (start, end) -> bytes(app, start, end));
            // The first successful read after entering a balance pins the Android
            // counter. Never overwrite a newer edit made while the query ran.
            if (response.state == State.READY && response.plan != saved) {
                synchronized (Tracker.class) {
                    if (saved.encode().equals(prefs(app).getString("plan", null)))
                        save(app, response.plan);
                }
            }
            MAIN.post(() -> callback.accept(response));
        });
    }

    private static boolean allowed(Context app) {
        AppOpsManager ops = app.getSystemService(AppOpsManager.class);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), app.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    @SuppressWarnings("deprecation") // TYPE_MOBILE is required by querySummaryForDevice.
    private static long bytes(Context app, Instant start, Instant end) {
        if (start.toEpochMilli() >= end.toEpochMilli()) return 0;
        NetworkStatsManager stats = app.getSystemService(NetworkStatsManager.class);
        NetworkStats.Bucket bucket;
        try {
            bucket = stats.querySummaryForDevice(
                    ConnectivityManager.TYPE_MOBILE, null, start.toEpochMilli(), end.toEpochMilli());
        } catch (RemoteException unavailable) {
            throw new IllegalStateException("Mobile usage unavailable", unavailable);
        }
        if (bucket == null || bucket.getRxBytes() < 0 || bucket.getTxBytes() < 0)
            throw new IllegalStateException("Mobile usage unavailable");
        return Math.addExact(bucket.getRxBytes(), bucket.getTxBytes());
    }
}
