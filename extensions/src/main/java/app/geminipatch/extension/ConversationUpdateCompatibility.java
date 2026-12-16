package app.geminipatch.extension;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.Objects;

/** Removes only the identified conversation-version warning from a copy of a native response. */
public final class ConversationUpdateCompatibility {
    private static final String ENGLISH_TITLE = "conversation requires an update";
    private static final String ENGLISH_BODY = "this conversation was created with a newer version of gemini";
    private static final String CHAT_TITLE = "update required for this chat";
    private static final String CHAT_BODY = "this chat was created in a newer version of gemini";
    private static final String JAPANESE_TITLE = "会話するには更新が必要です";
    private static final String JAPANESE_BODY = "この会話は新しいバージョンのgeminiを使用して作成されました";

    private static final String HEBREW_TITLE = "צריך עדכון בשביל השיחה הזאת";
    private static final String HEBREW_BODY = "השיחה הזו נוצרה בגרסה חדשה יותר של gemini.";

    private ConversationUpdateCompatibility() {}

    public static Object filter(Object original, String profile) {
        if (original == null) return null;
        String[] parts = profile.split(":", -1);
        Class<?> type = original.getClass();
        if (!type.getName().equals(parts[0])) return original;
        try {
            traceHistory(original, parts);
            Field presence = type.getField(parts[2]);
            Object response = original;
            for (int i = 6; i < parts.length; i += 2) {
                response = filterField(response, presence, type.getField(parts[i]), Integer.parseInt(parts[i + 1]), parts);
            }
            return response;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return original;
        }
    }

    // Only when explicitly enabled for a test session. Never log account, conversation or message data.
    private static void traceHistory(Object original, String[] parts) {
        if (parts.length != 8 || !android.util.Log.isLoggable("GPChatProbe", android.util.Log.DEBUG)) return;
        try {
            Class<?> type = original.getClass();
            Object list = type.getField("c").get(original);
            String rows = !(list instanceof java.util.List) ? "unknown"
                    : ((java.util.List<?>) list).isEmpty() ? "empty" : "present";
            String notice = "none";
            if ((type.getField(parts[2]).getInt(original) & Integer.parseInt(parts[7])) != 0) {
                Object warning = type.getField(parts[6]).get(original);
                notice = "other";
                if (warning != null && warning.getClass().getName().equals(parts[1])) {
                    String title = (String) warning.getClass().getField(parts[3]).get(warning);
                    String body = (String) warning.getClass().getField(parts[4]).get(warning);
                    if (matchesUpdate(title, body)) notice = "update";
                    else if (title != null && body != null
                            && "Can't open on mobile".equalsIgnoreCase(title.trim().replace('\u2019', '\''))
                            && body.trim().startsWith("To view or edit this conversation, go to the Gemini web app"))
                        notice = "mobile";
                }
            }
            android.util.Log.d("GPChatProbe", "history rows=" + rows + " notice=" + notice);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            android.util.Log.d("GPChatProbe", "history format=unknown");
        }
    }

    private static Object filterField(Object original, Field presence, Field warning, int bit, String[] parts)
            throws ReflectiveOperationException {
        int mask = presence.getInt(original);
        if ((mask & bit) == 0) return original;
        Object punt = warning.get(original);
        if (punt == null || !punt.getClass().getName().equals(parts[1])) return original;
        Class<?> type = punt.getClass();
        if (type.getField(parts[5]).getInt(punt) != 1) return original;
        String title = (String) type.getField(parts[3]).get(punt);
        String body = (String) type.getField(parts[4]).get(punt);
        if (!matchesUpdate(title, body)) return original;

        Class<?> responseType = original.getClass();
        Object builder = responseType.getMethod("toBuilder").invoke(original);
        builder.getClass().getMethod("copyOnWrite").invoke(builder);
        Object mutable = builderInstance(builder);
        if (mutable == original || !responseType.isInstance(mutable)) return original;
        presence.setInt(mutable, mask & ~bit);
        warning.set(mutable, null);
        Object result = builder.getClass().getMethod("build").invoke(builder);

        if (presence.getInt(original) != mask || warning.get(original) != punt
                || presence.getInt(result) != (mask & ~bit) || warning.get(result) != null) return original;
        for (Field field : responseType.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.equals(presence) || field.equals(warning)) continue;
            if (!Objects.equals(field.get(original), field.get(result))) return original;
        }
        return result;
    }

    private static Object builderInstance(Object builder) throws ReflectiveOperationException {
        for (Class<?> type = builder.getClass(); type != null; type = type.getSuperclass()) {
            Field instance;
            try {
                instance = type.getDeclaredField("instance");
            } catch (NoSuchFieldException absent) {
                continue;
            }
            instance.setAccessible(true);
            return instance.get(builder);
        }
        throw new NoSuchFieldException("instance");
    }

    // RTL notices can wrap the Latin product name in direction marks or isolates.
    // Match a normalized copy only. The server may localize the notice independently of the app.
    private static String normalizeHebrew(String text) {
        StringBuilder result = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\u061c' || ch == '\u200e' || ch == '\u200f'
                    || (ch >= '\u202a' && ch <= '\u202e') || (ch >= '\u2066' && ch <= '\u2069')) continue;
            if (Character.isWhitespace(ch) || Character.isSpaceChar(ch)) {
                space = result.length() > 0;
                continue;
            }
            if (space) result.append(' ');
            space = false;
            result.append(ch);
        }
        return result.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean matchesUpdate(String title, String body) {
        if (title == null || body == null || title.length() > 4096 || body.length() > 4096) return false;
        if (title.trim().toLowerCase(Locale.ROOT).equals(CHAT_TITLE)) {
            return body.trim().toLowerCase(Locale.ROOT).startsWith(CHAT_BODY);
        }
        if (title.trim().toLowerCase(Locale.ROOT).equals(ENGLISH_TITLE)) {
            return body.trim().toLowerCase(Locale.ROOT).startsWith(ENGLISH_BODY);
        }
        if (normalizeHebrew(title).equals(HEBREW_TITLE)) {
            return normalizeHebrew(body).startsWith(HEBREW_BODY);
        }
        return title.trim().equals(JAPANESE_TITLE)
                && body.replace(" ", "").replace("\u3000", "").replace("\n", "").replace("\r", "")
                .toLowerCase(Locale.ROOT).startsWith(JAPANESE_BODY);
    }
}
