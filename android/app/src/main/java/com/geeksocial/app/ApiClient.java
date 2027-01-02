package com.geeksocial.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class ApiClient {
    public static final String BASE = "https://geeksocial.onrender.com/api";

    private ApiClient() {}

    public static JSONObject register(String username, String password, boolean acceptedTerms) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username);
        body.put("password", password);
        body.put("acceptedTerms", acceptedTerms);
        body.put("acceptedPrivacy", acceptedTerms);
        return post("/users/register", body, null);
    }

    public static JSONObject login(String username, String password) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username);
        body.put("password", password);
        return post("/users/login", body, null);
    }

    public static void logout(String token) {
        try {
            post("/users/logout", new JSONObject(), token);
        } catch (Exception ignored) {
        }
    }

    public static JSONArray listPosts(String token) throws Exception {
        return get("/posts/list", token).getJSONArray("posts");
    }

    public static JSONObject createPost(String token, String text) throws Exception {
        JSONObject body = new JSONObject();
        body.put("text", text);
        return post("/posts/create", body, token);
    }

    public static void likePost(String token, int postId) throws Exception {
        JSONObject body = new JSONObject();
        body.put("postId", postId);
        post("/posts/like", body, token);
    }

    public static void unlikePost(String token, int postId) throws Exception {
        JSONObject body = new JSONObject();
        body.put("postId", postId);
        post("/posts/unlike", body, token);
    }

    public static void comment(String token, int postId, String text) throws Exception {
        JSONObject body = new JSONObject();
        body.put("postId", postId);
        body.put("text", text);
        post("/posts/comment", body, token);
    }

    public static JSONObject getUser(String username, String token) throws Exception {
        return get("/users/get?username=" + URLEncoder.encode(username, "UTF-8"), token).getJSONObject("user");
    }

    public static JSONArray listUsers() throws Exception {
        return get("/users/list", null).getJSONArray("users");
    }

    public static JSONArray contacts(String token) throws Exception {
        return get("/messages/contacts", token).getJSONArray("contacts");
    }

    public static JSONArray conversation(String token, String other) throws Exception {
        return get("/messages/get?with=" + URLEncoder.encode(other, "UTF-8"), token).getJSONArray("messages");
    }

    public static void sendMessage(String token, String recipient, String text) throws Exception {
        JSONObject body = new JSONObject();
        body.put("recipient", recipient);
        body.put("text", text);
        post("/messages/send", body, token);
    }

    public static void markRead(String token, String sender) throws Exception {
        JSONObject body = new JSONObject();
        body.put("sender", sender);
        post("/messages/read", body, token);
    }

    public static int unreadFrom(String token, String from) throws Exception {
        return get("/messages/unread?from=" + URLEncoder.encode(from, "UTF-8"), token).optInt("unreadCount", 0);
    }

    public static void acceptTerms(String token) throws Exception {
        post("/users/accept-terms", new JSONObject(), token);
    }

    public static void report(String token, String targetType, int targetId, String targetUsername, String reason) throws Exception {
        JSONObject body = new JSONObject();
        body.put("targetType", targetType);
        body.put("targetId", targetId);
        if (targetUsername != null) body.put("targetUsername", targetUsername);
        body.put("reason", reason);
        post("/reports", body, token);
    }

    public static void block(String token, String username) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username);
        post("/users/block", body, token);
    }

    public static void deleteAccount(String token, String password) throws Exception {
        JSONObject body = new JSONObject();
        body.put("password", password);
        post("/users/delete", body, token);
    }

    private static JSONObject get(String path, String token) throws Exception {
        return request("GET", path, null, token);
    }

    private static JSONObject post(String path, JSONObject body, String token) throws Exception {
        return request("POST", path, body, token);
    }

    private static JSONObject request(String method, String path, JSONObject body, String token) throws Exception {
        URL url = new URL(BASE + path);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IllegalStateException("GeekSocial only talks to the server over HTTPS");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(60000);
        conn.setReadTimeout(60000);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Content-Type", "application/json");
        if (token != null) {
            conn.setRequestProperty("Authorization", "Bearer " + token);
        }
        if (body != null) {
            conn.setDoOutput(true);
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
        }
        int status = conn.getResponseCode();
        InputStream stream = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        String response = readAll(stream);
        conn.disconnect();
        JSONObject json;
        try {
            json = response.isEmpty() ? new JSONObject() : new JSONObject(response);
        } catch (Exception parseError) {
            throw new Exception("Server needs update, try again later");
        }
        if (status < 200 || status >= 300 || !json.optBoolean("success", status < 300)) {
            throw new Exception(json.optString("message", "HTTP " + status));
        }
        return json;
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = stream.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
