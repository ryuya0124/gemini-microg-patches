package app.geminipatch.extension;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DialogFragment;
import android.app.FragmentManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.JsonReader;

import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** An advisory check only. This never downloads an APK or changes account access. */
public final class MicrogUpdates {
    private static final String PROVIDER = "app.revanced.android.gms";
    private static final String API = "https://api.github.com/repos/MorpheApp/MicroG-RE/releases/latest";
    private static final String RELEASES = "https://github.com/MorpheApp/MicroG-RE/releases/latest";
    private static final String PREFS = "morphe_microg_updates";
    private static final String TAG = "morphe.microg.update";
    private static final long HOUR = 3600000L;
    private static final AtomicBoolean busy = new AtomicBoolean();

    private MicrogUpdates() {}

    static String version(String tag) {
        if (tag == null || !tag.matches("[vV]?[0-9]{1,8}([.][0-9]{1,8}){2}")) return null;
        return Character.isDigit(tag.charAt(0)) ? tag : tag.substring(1);
    }

    static boolean older(String installed, String latest) {
        if (installed == null || latest == null) return false;
        String[] a = installed.split("[.]");
        String[] b = latest.split("[.]");
        for (int i = 0; i < 3; i++) {
            int x = Integer.parseInt(a[i]), y = Integer.parseInt(b[i]);
            if (x != y) return x < y;
        }
        return false;
    }

    private static String fetch() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(API).openConnection();
        try {
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "Gemini-microG-patches");
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (connection.getResponseCode() != 200) return null;
            try (JsonReader json = new JsonReader(new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                String tag = null;
                boolean draft = true, preview = true;
                json.beginObject();
                while (json.hasNext()) {
                    switch (json.nextName()) {
                        case "tag_name": tag = version(json.nextString()); break;
                        case "draft": draft = json.nextBoolean(); break;
                        case "prerelease": preview = json.nextBoolean(); break;
                        default: json.skipValue();
                    }
                }
                json.endObject();
                return draft || preview ? null : tag;
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String installed(Context context) throws Exception {
        PackageInfo info = context.getPackageManager().getPackageInfo(PROVIDER, 0);
        if (info.applicationInfo == null || !info.applicationInfo.enabled) return null;
        String name = version(info.versionName);
        // Other GmsCore distributions use the same package with a 0.x version scheme.
        return name == null || name.startsWith("0.") ? null : name;
    }

    static void check(Activity activity, String permissionTag) {
        if (activity.isFinishing() || activity.isDestroyed() || !busy.compareAndSet(false, true)) return;
        WeakReference<Activity> ref = new WeakReference<>(activity);
        Context context = activity.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                checkInBackground(context, ref, permissionTag);
            }
        }, "microG-release-check").start();
    }

    private static void checkInBackground(Context context, WeakReference<Activity> ref, String permissionTag) {
        try {
            String current = installed(context);
            if (current == null) return;
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            long next = prefs.getLong("next", 0);
            String latest = version(prefs.getString("stable", null));
            if (next <= now || next - now > 24 * HOUR) {
                prefs.edit().remove("stable").putLong("next", now + HOUR).apply();
                latest = fetch();
                if (latest == null) return;
                prefs.edit().putLong("next", now + 24 * HOUR).putString("stable", latest).apply();
            }
            if (!older(current, latest) || latest.equals(prefs.getString("seen", null))) return;
            String stable = latest;
            Activity target = ref.get();
            if (target != null) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    show(target, permissionTag, current, stable);
                }
            }, 1500);
        } catch (Exception ignored) {
            // Missing provider, offline or unreadable response. Never block Gemini.
        } finally {
            busy.set(false);
        }
    }

    private static void show(Activity activity, String permissionTag, String current, String latest) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (latest.equals(activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("seen", null))) return;
        FragmentManager manager = activity.getFragmentManager();
        if (manager.isDestroyed() || manager.isStateSaved() ||
                manager.findFragmentByTag(permissionTag) != null || manager.findFragmentByTag(TAG) != null) return;
        Bundle args = new Bundle();
        args.putString("installed", current);
        args.putString("latest", latest);
        UpdateDialog dialog = new UpdateDialog();
        dialog.setArguments(args);
        dialog.show(manager, TAG);
    }

    public static final class UpdateDialog extends DialogFragment implements DialogInterface.OnClickListener {
        public UpdateDialog() {}

        @Override public Dialog onCreateDialog(Bundle state) {
            String current = getArguments().getString("installed");
            String latest = getArguments().getString("latest");
            String title, message, open, later;
            switch (Locale.getDefault().getLanguage()) {
                case "ja":
                    title = "microG RE の更新があります";
                    message = "現在のバージョンは " + current + " です。接続エラーが出る場合は、" + latest + " への更新をお試しください。";
                    open = "更新ページを開く";
                    later = "今はしない";
                    break;
                case "ko":
                    title = "microG RE 업데이트";
                    message = "현재 버전은 " + current + "입니다. 연결 오류가 발생하면 " + latest + " 버전으로 업데이트해 보세요.";
                    open = "업데이트 페이지 열기";
                    later = "나중에";
                    break;
                default:
                    title = "microG RE update available";
                    message = "You have " + current + ". If Gemini has trouble connecting, try updating to " + latest + ".";
                    open = "View update";
                    later = "Not now";
            }
            return new AlertDialog.Builder(getActivity()).setTitle(title).setMessage(message)
                    .setNegativeButton(later, this)
                    .setPositiveButton(open, this)
                    .create();
        }

        @Override public void onClick(DialogInterface dialog, int which) {
            if (which == DialogInterface.BUTTON_POSITIVE) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES)));
                } catch (RuntimeException unavailable) {
                    // Let the user retry later if the profile has no browser.
                    return;
                }
            }
            rememberChoice();
        }

        @Override public void onCancel(DialogInterface dialog) {
            rememberChoice();
            super.onCancel(dialog);
        }

        private void rememberChoice() {
            Activity activity = getActivity();
            if (activity != null) activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString("seen", getArguments().getString("latest")).apply();
        }
    }
}
