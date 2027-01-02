import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

public class NetworkClient {
    public static final String LOCALHOST_SERVER = "http://127.0.0.1:8080";
    public static final String CLOUD_SERVER = "https://geeksocial.onrender.com";

    private static String SERVER_BASE = initializeServerBase();
    private static final Gson gson = new Gson();
    private static boolean useNetwork = false;
    private static String authToken;

    private static String initializeServerBase() {
        String cloudServer = System.getenv("SOCIAL_APP_SERVER");
        if (cloudServer != null && !cloudServer.isBlank()) {
            return stripApiSuffix(cloudServer.trim());
        }
        if ("true".equalsIgnoreCase(System.getenv("LOCAL_SERVER"))) {
            return LOCALHOST_SERVER;
        }
        return CLOUD_SERVER;
    }

    private static String stripApiSuffix(String url) {
        String trimmed = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        if (trimmed.endsWith("/api")) {
            return trimmed.substring(0, trimmed.length() - 4);
        }
        return trimmed;
    }

    public static String getServerBase() {
        return SERVER_BASE;
    }

    public static void setServerURL(String url) {
        SERVER_BASE = stripApiSuffix(url);
        System.out.println("[NetworkClient] Server URL changed to: " + SERVER_BASE);
    }

    public static void useCloudServer() {
        SERVER_BASE = CLOUD_SERVER;
        System.out.println("[NetworkClient] Switched to cloud server: " + SERVER_BASE);
    }

    public static void useLocalServer() {
        SERVER_BASE = LOCALHOST_SERVER;
        System.out.println("[NetworkClient] Switched to local server: " + SERVER_BASE);
    }

    public static void enableNetwork(boolean enabled) {
        useNetwork = enabled;
        if (!enabled) {
            authToken = null;
        }
        System.out.println(enabled
            ? "Network mode enabled - using server at " + SERVER_BASE
            : "Local mode enabled - using local files");
    }

    public static boolean isNetworkEnabled() {
        return useNetwork;
    }

    public static String getAuthToken() {
        return authToken;
    }

    public static void clearSession() {
        authToken = null;
    }

    public static boolean isServerAvailable() {
        try {
            String response = sendRequest("GET", api("/health"), "", false);
            return response != null && response.contains("\"success\"");
        } catch (Exception e) {
            System.out.println("[NetworkClient] Server unavailable: " + e.getMessage());
            return false;
        }
    }

    public static boolean registerUser(String username, String password) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("username", username);
        body.addProperty("password", password);
        body.addProperty("acceptedTerms", true);
        body.addProperty("acceptedPrivacy", true);
        String response = sendRequest("POST", api("/users/register"), body.toString(), false);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        return result.get("success").getAsBoolean();
    }

    public static JsonObject loginUser(String username, String password) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("username", username);
        body.addProperty("password", password);
        String response = sendRequest("POST", api("/users/login"), body.toString(), false);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        if (result.get("success").getAsBoolean()) {
            if (result.has("token") && !result.get("token").isJsonNull()) {
                authToken = result.get("token").getAsString();
            }
            return result.getAsJsonObject("user");
        }
        return null;
    }

    public static void acceptTerms() throws Exception {
        sendRequest("POST", api("/users/accept-terms"), "{}", true);
    }

    public static void logoutUser() {
        try {
            if (authToken != null) {
                sendRequest("POST", api("/users/logout"), "{}", true);
            }
        } catch (Exception ignored) {
        } finally {
            authToken = null;
        }
    }

    public static JsonObject getUser(String username) throws Exception {
        String response = sendRequest("GET", api("/users/get?username=" + encode(username)), "", false);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        if (result.get("success").getAsBoolean()) {
            return result.getAsJsonObject("user");
        }
        return null;
    }

    public static JsonArray listUsers() throws Exception {
        String response = sendRequest("GET", api("/users/list"), "", false);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        if (result.get("success").getAsBoolean()) {
            return result.getAsJsonArray("users");
        }
        return new JsonArray();
    }

    public static void updateUser(String username, String displayName, String profilePhoto) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("username", username);
        if (displayName != null) body.addProperty("displayName", displayName);
        if (profilePhoto != null) body.addProperty("profilePhoto", profilePhoto);
        sendRequest("POST", api("/users/update"), body.toString(), true);
    }

    public static void followUser(String follower, String followee) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("follower", follower);
        body.addProperty("followee", followee);
        sendRequest("POST", api("/users/follow"), body.toString(), true);
    }

    public static void unfollowUser(String follower, String followee) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("follower", follower);
        body.addProperty("followee", followee);
        sendRequest("POST", api("/users/unfollow"), body.toString(), true);
    }

    public static void createPost(String author, String text, String media) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("author", author);
        if (text != null) body.addProperty("text", text);
        if (media != null) body.addProperty("media", media);
        sendRequest("POST", api("/posts/create"), body.toString(), true);
    }

    public static JsonArray listPosts() throws Exception {
        String response = sendRequest("GET", api("/posts/list"), "", authToken != null);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        if (result.get("success").getAsBoolean()) {
            return result.getAsJsonArray("posts");
        }
        return new JsonArray();
    }

    public static void likePost(int postIndex, String username) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("postIndex", postIndex);
        body.addProperty("username", username);
        sendRequest("POST", api("/posts/like"), body.toString(), true);
    }

    public static void unlikePost(int postIndex, String username) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("postIndex", postIndex);
        body.addProperty("username", username);
        sendRequest("POST", api("/posts/unlike"), body.toString(), true);
    }

    public static void commentPost(int postIndex, String author, String text) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("postIndex", postIndex);
        body.addProperty("author", author);
        body.addProperty("text", text);
        sendRequest("POST", api("/posts/comment"), body.toString(), true);
    }

    public static void sendMessage(String sender, String recipient, String text) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("sender", sender);
        body.addProperty("recipient", recipient);
        body.addProperty("text", text);
        sendRequest("POST", api("/messages/send"), body.toString(), true);
    }

    public static JsonArray getConversation(String user1, String user2) throws Exception {
        String response = sendRequest("GET",
            api("/messages/get?user1=" + encode(user1) + "&user2=" + encode(user2)), "", true);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        if (result.get("success").getAsBoolean()) {
            return result.getAsJsonArray("messages");
        }
        return new JsonArray();
    }

    public static Set<String> getContacts(String username) throws Exception {
        String response = sendRequest("GET", api("/messages/contacts?username=" + encode(username)), "", true);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        Set<String> contacts = new HashSet<>();
        if (result.get("success").getAsBoolean()) {
            JsonArray arr = result.getAsJsonArray("contacts");
            for (JsonElement el : arr) {
                contacts.add(el.getAsString());
            }
        }
        return contacts;
    }

    public static int getUnreadCount(String username) throws Exception {
        String response = sendRequest("GET", api("/messages/unread?username=" + encode(username)), "", true);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        if (result.get("success").getAsBoolean()) {
            return result.get("unreadCount").getAsInt();
        }
        return 0;
    }

    public static int getUnreadCountFrom(String username, String from) throws Exception {
        String response = sendRequest("GET",
            api("/messages/unread?username=" + encode(username) + "&from=" + encode(from)), "", true);
        JsonObject result = JsonParser.parseString(response).getAsJsonObject();
        if (result.get("success").getAsBoolean()) {
            return result.get("unreadCount").getAsInt();
        }
        return 0;
    }

    public static void markAsRead(String sender) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("sender", sender);
        sendRequest("POST", api("/messages/read"), body.toString(), true);
    }

    private static String api(String path) {
        return SERVER_BASE + "/api" + path;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String sendRequest(String method, String endpoint, String body, boolean auth) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) URI.create(endpoint).toURL().openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        boolean cloud = SERVER_BASE.startsWith("https://");
        conn.setConnectTimeout(cloud ? 60000 : 5000);
        conn.setReadTimeout(cloud ? 60000 : 8000);
        if (auth && authToken != null) {
            conn.setRequestProperty("Authorization", "Bearer " + authToken);
        }

        if (body != null && !body.isEmpty() && (method.equals("POST") || method.equals("PUT"))) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }

        try {
            int status = conn.getResponseCode();
            InputStream stream = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
            String response = stream == null ? "" : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            if (status >= 200 && status < 300) {
                return response;
            }
            String message = "HTTP " + status;
            try {
                JsonObject err = JsonParser.parseString(response).getAsJsonObject();
                if (err.has("message")) message = err.get("message").getAsString();
            } catch (Exception ignored) {
            }
            throw new Exception(message);
        } finally {
            conn.disconnect();
        }
    }
}
