import android.os.Looper;
import dalvik.system.DexClassLoader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.json.JSONArray;
import org.json.JSONObject;

// Run the injected receivers on synthetic messages. Never access saved chats.
public final class ConversationProbe {
    private static ClassLoader loader;
    private static JSONObject fields;
    private static int cases;

    private static String binaryName(String descriptor) {
        return descriptor.substring(1, descriptor.indexOf(';')).replace('/', '.');
    }

    private static Object blank(String descriptor) throws Exception {
        Constructor<?> constructor = loader.loadClass(binaryName(descriptor)).getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }

    private static void test(String owner, String response, String field, int bit, String title,
                             String body, int behavior, boolean update) throws Exception {
        Object input = blank(response);
        Object warning = blank(fields.getString("warningType"));
        Class<?> type = input.getClass();
        warning.getClass().getField(fields.getString("warningTitle")).set(warning, title);
        warning.getClass().getField(fields.getString("warningBody")).set(warning, body);
        warning.getClass().getField(fields.getString("warningBehavior")).setInt(warning, behavior);
        String presence = fields.getString("presenceField");
        type.getField(presence).setInt(input, bit);
        type.getField(field).set(input, warning);
        Method helper = loader.loadClass(binaryName(owner)).getDeclaredMethod("morpheFilterConversationUpdate", Object.class);
        helper.setAccessible(true);
        Object result = helper.invoke(null, input);
        boolean removed = type.getField(presence).getInt(result) == 0 && type.getField(field).get(result) == null;
        if (removed != update || (!update && input != result)
                || type.getField(presence).getInt(input) != bit || type.getField(field).get(input) != warning) {
            throw new AssertionError(response + "." + field + " case=" + cases
                    + " expected removal=" + update + " got=" + removed);
        }
        cases++;
    }

    private static void exercise(String owner, String response, String field, int bit, String stage) throws Exception {
        String title = "Update required for this chat";
        String body = "This chat was created in a newer version of Gemini. To continue chatting, update the app.";
        test(owner, response, field, bit, title, body, 1, !stage.equals("baseline"));
        test(owner, response, field, bit, "Conversation requires an update",
                "This conversation was created with a newer version of Gemini.", 1, true);
        test(owner, response, field, bit, "会話するには更新が必要です",
                "この会話は新しいバージョンの Gemini を使用して作成されました。", 1, true);
        test(owner, response, field, bit, title, body, 2, false);
        test(owner, response, field, bit, title, "This action is unavailable.", 1, false);
        test(owner, response, field, bit, "Can't open on mobile", body, 1, false);
        test(owner, response, field, bit, "Can't open on mobile",
                "To view or edit this conversation, go to the Gemini web app or update your app.", 1, false);

        // Issue #16. The surrounding app UI may be English while the notice is in Hebrew.
        String heTitle = "צריך עדכון בשביל השיחה הזאת";
        String heBody = "השיחה הזו נוצרה בגרסה חדשה יותר של Gemini. כדי להמשיך בשיחה, צריך לעדכן את האפליקציה.";
        boolean hebrew = stage.equals("fixed");
        test(owner, response, field, bit, heTitle, heBody, 1, hebrew);
        test(owner, response, field, bit, "\u200f" + heTitle + "\u200f",
                heBody.replace("של Gemini", "של\u00a0\u2066Gemini\u2069").replace("יותר ", "יותר\n"), 1, hebrew);
        test(owner, response, field, bit, heTitle, heBody, 2, false);
        test(owner, response, field, bit, heTitle, "כדי להמשיך בשיחה, צריך לעדכן את האפליקציה.", 1, false);
        test(owner, response, field, bit, "Can't open on mobile", heBody, 1, false);
        test(owner, response, field, bit, heTitle, body, 1, false);
    }

    public static void main(String[] args) throws Exception {
        Looper.prepareMainLooper();
        loader = new DexClassLoader(args[0], args[1], null, ConversationProbe.class.getClassLoader());
        JSONObject profile = new JSONObject(new String(Files.readAllBytes(Paths.get(args[1], "profile.json")),
                StandardCharsets.UTF_8));
        JSONObject hook = profile.getJSONObject("hooks").getJSONObject("CONVERSATION_UPDATE_WARNING");
        fields = hook.getJSONObject("values");
        JSONObject bits = hook.getJSONObject("integers");
        exercise(hook.getString("className"), fields.getString("historyResponse"),
                fields.getString("historyWarningFields"), bits.getInt("historyPresence"), args[2]);
        JSONArray owners = hook.getJSONArray("methodSignatures");
        if (owners.length() == 0) throw new AssertionError("Missing reply wrapper");
        String[] replies = fields.getString("replyWarningFields").split(",");
        for (int i = 0; i < owners.length(); i++) {
            String owner = owners.getString(i);
            exercise(owner, fields.getString("replyResponse"), replies[0], bits.getInt("replyPresence"), args[2]);
            exercise(owner, fields.getString("replyResponse"), replies[1], bits.getInt("replyThreadPresence"), args[2]);
        }
        System.out.println("Verified " + cases + " cases, " + owners.length() + " reply wrapper(s)");
        System.out.println("PASS " + args[3] + " " + args[2]);
    }
}
