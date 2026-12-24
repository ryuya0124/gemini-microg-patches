package app.geminipatch.extension;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class GeminiLocationFallback {
    private static final int API_UNAVAILABLE = 17;
    private static final long MAX_AGE_NANOS = TimeUnit.MINUTES.toNanos(2);
    private static final String FUTURE_INTERFACE = "com.google.common.util.concurrent.ListenableFuture";

    private static final String MICROG = "app.revanced.android.gms";
    /** Gemini sets no limit of its own, and microG keeps waiting while it finds no location. */
    static final long WAIT_MS = TimeUnit.SECONDS.toMillis(10);

    private GeminiLocationFallback() {}

    /**
     * microG RE offers its location service only under its own name. Ask for that one if microG may
     * use the location. Otherwise keep [action], which fails at once and leads to the fallback.
     */
    public static String serviceAction(String action) {
        try {
            Context context = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (context == null) return action;
            PackageManager packages = context.getPackageManager();
            if (packages.checkPermission(Manifest.permission.ACCESS_COARSE_LOCATION, MICROG)
                    != PackageManager.PERMISSION_GRANTED) return action;
            String renamed = "app.revanced" + action.substring(action.indexOf(".android."));
            return packages.resolveService(new Intent(renamed).setPackage(MICROG), 0) != null ? renamed : action;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return action;
        }
    }

    public static Object wrap(Object original, Context context, Class<?> exceptionType,
                              String statusField, String codeField) {
        // Delegate listener scheduling, cancellation and timeouts to the original future.
        if (original == null) return null;
        try {
            Class<?> futureInterface = Class.forName(FUTURE_INTERFACE, false, original.getClass().getClassLoader());
            if (!futureInterface.isInstance(original)) return original;
            return Proxy.newProxyInstance(futureInterface.getClassLoader(), new Class<?>[] { futureInterface },
                    new InvocationHandler() {
                        private volatile boolean expired;

                        @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                            if (method.getDeclaringClass() == Object.class) {
                                if ("equals".equals(method.getName())) return proxy == args[0];
                                if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                            }
                            if ("addListener".equals(method.getName())) {
                                Runnable listener = once((Runnable) args[0]);
                                method.invoke(original, listener, args[1]);
                                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                                    @Override public void run() {
                                        Future<?> pending = (Future<?>) original;
                                        if (pending.isDone()) return;
                                        expired = true;
                                        pending.cancel(true);
                                        ((Executor) args[1]).execute(listener);
                                    }
                                }, WAIT_MS);
                                return null;
                            }
                            if (expired) switch (method.getName()) {
                                case "isDone": return true;
                                case "isCancelled": case "cancel": return false;
                                case "get": return lastNetworkLocation(context);
                            }
                            try {
                                return method.invoke(original, args);
                            } catch (InvocationTargetException callFailure) {
                                Throwable failure = callFailure.getCause();
                                if ("get".equals(method.getName()) && failure instanceof ExecutionException
                                        && apiUnavailable(failure.getCause(), exceptionType, statusField, codeField)) {
                                    return lastNetworkLocation(context);
                                }
                                throw failure;
                            }
                        }
                    });
        } catch (ClassNotFoundException | IllegalArgumentException | SecurityException unavailable) {
            return original;
        }
    }

    private static Runnable once(Runnable listener) {
        AtomicBoolean started = new AtomicBoolean();
        return new Runnable() {
            @Override public void run() {
                if (started.compareAndSet(false, true)) listener.run();
            }
        };
    }

    private static boolean apiUnavailable(Throwable failure, Class<?> exceptionType,
                                          String statusField, String codeField) {
        if (!exceptionType.isInstance(failure)) return false;
        try {
            Object status = exceptionType.getField(statusField).get(failure);
            return status != null && status.getClass().getField(codeField).getInt(status) == API_UNAVAILABLE;
        } catch (ReflectiveOperationException | SecurityException changedApi) {
            return false;
        }
    }

    private static Location lastNetworkLocation(Context context) {
        if (context == null || context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return null;
        try {
            LocationManager manager = context.getSystemService(LocationManager.class);
            if (manager == null || !manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return null;
            Location location = manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (location == null) return null;
            long age = SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
            return age >= 0 && age <= MAX_AGE_NANOS ? location : null;
        } catch (IllegalArgumentException | SecurityException unavailable) {
            return null;
        }
    }
}
