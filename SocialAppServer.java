import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

public class SocialAppServer {
    private static final int PORT = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
    private static final Gson gson = new GsonBuilder().create();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long SESSION_TTL_MS = 30L * 24 * 60 * 60 * 1000;
    private static final int MAX_BODY_BYTES = 64 * 1024;

    static DataStore store;
    private static HttpServer server;

    public static void main(String[] args) throws IOException {
        store = DataStores.openFromEnvironment();
        String host = System.getenv().getOrDefault("HOST", "0.0.0.0");
        server = HttpServer.create(new InetSocketAddress(host, PORT), 0);
        server.setExecutor(Executors.newFixedThreadPool(10));

        server.createContext("/api/health", new HealthHandler());
        server.createContext("/api/admin/reset-password", new AdminResetPasswordHandler());
        server.createContext("/api/users/register", new RegisterHandler());
        server.createContext("/api/users/login", new LoginHandler());
        server.createContext("/api/users/logout", new LogoutHandler());
        server.createContext("/api/users/get", new GetUserHandler());
        server.createContext("/api/users/list", new ListUsersHandler());
        server.createContext("/api/users/update", new UpdateUserHandler());
        server.createContext("/api/users/follow", new FollowHandler());
        server.createContext("/api/users/unfollow", new UnfollowHandler());

        server.createContext("/api/posts/create", new CreatePostHandler());
        server.createContext("/api/posts/list", new ListPostsHandler());
        server.createContext("/api/posts/like", new LikePostHandler());
        server.createContext("/api/posts/unlike", new UnlikePostHandler());
        server.createContext("/api/posts/comment", new CommentPostHandler());

        server.createContext("/api/messages/send", new SendMessageHandler());
        server.createContext("/api/messages/get", new GetConversationHandler());
        server.createContext("/api/messages/contacts", new GetContactsHandler());
        server.createContext("/api/messages/unread", new GetUnreadCountHandler());
        server.createContext("/api/messages/read", new MarkReadHandler());

        server.createContext("/api/media/upload", new UploadMediaHandler());
        server.createContext("/api/media/download", new DownloadMediaHandler());

        server.start();
        System.out.println("GeekSocial server started");
        System.out.println("Host: " + host);
        System.out.println("Port: " + PORT);
        System.out.println("Storage: " + store.storageName());
        System.out.println("API: http://" + host + ":" + PORT + "/api");
    }

    public static void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    static void sendJsonResponse(HttpExchange exchange, int statusCode, Map<String, Object> data) throws IOException {
        String response = gson.toJson(data);
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Admin-Key");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("success", false);
        error.put("message", message);
        sendJsonResponse(exchange, status, error);
    }

    static boolean handleOptionsOrReject(HttpExchange exchange, String expectedMethod) throws IOException {
        String method = exchange.getRequestMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            sendJsonResponse(exchange, 200, Map.of("success", true));
            return true;
        }
        if (!expectedMethod.equalsIgnoreCase(method)) {
            sendError(exchange, 405, "Method not allowed");
            return true;
        }
        return false;
    }

    static Map<String, String> getQueryParams(String query) {
        Map<String, String> params = new HashMap<>();
        if (query == null || query.isEmpty()) return params;
        for (String param : query.split("&")) {
            String[] kv = param.split("=", 2);
            if (kv.length == 2) {
                params.put(urlDecode(kv[0]), urlDecode(kv[1]));
            } else if (kv.length == 1 && !kv[0].isEmpty()) {
                params.put(urlDecode(kv[0]), "");
            }
        }
        return params;
    }

    static String urlDecode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    static String getRequestBody(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) {
            throw new IllegalArgumentException("Request body is too large");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    static JsonObject readJson(HttpExchange exchange) throws IOException {
        String body = getRequestBody(exchange);
        if (body == null || body.isBlank()) {
            throw new IllegalArgumentException("JSON body is required");
        }
        try {
            return JsonParser.parseString(body).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid JSON");
        }
    }

    static String requireString(JsonObject body, String field) {
        if (!body.has(field) || body.get(field).isJsonNull()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return body.get(field).getAsString();
    }

    static String optionalString(JsonObject body, String field) {
        if (!body.has(field) || body.get(field).isJsonNull()) return null;
        return body.get(field).getAsString();
    }

    static String requireAuth(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new AuthException("Authentication required");
        }
        String token = header.substring(7).trim();
        Models.SessionRecord session = store.findSession(token);
        if (session == null) {
            throw new AuthException("Invalid or expired session");
        }
        return session.username;
    }

    static String issueToken(String username) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        store.saveSession(token, username, System.currentTimeMillis() + SESSION_TTL_MS);
        return token;
    }

    static Map<String, Object> publicUser(Models.UserRecord user) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("username", user.username);
        json.put("displayName", user.displayName);
        json.put("profilePhoto", user.profilePhoto);
        json.put("followers", user.followers);
        json.put("following", user.following);
        return json;
    }

    static Map<String, Object> publicPost(Models.PostRecord post) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", post.id);
        json.put("author", post.author);
        json.put("text", post.text);
        json.put("media", post.media);
        json.put("timestamp", post.timestamp);
        json.put("likes", post.likes);
        List<Map<String, Object>> comments = new ArrayList<>();
        for (Models.CommentRecord comment : post.comments) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("author", comment.author);
            c.put("text", comment.text);
            c.put("timestamp", comment.timestamp);
            comments.add(c);
        }
        json.put("comments", comments);
        return json;
    }

    static Map<String, Object> publicMessage(Models.MessageRecord message) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", message.id);
        json.put("sender", message.sender);
        json.put("recipient", message.recipient);
        json.put("text", message.text);
        json.put("timestamp", message.timestamp);
        json.put("read", message.read);
        return json;
    }

    static Models.PostRecord resolvePost(JsonObject body) {
        if (body.has("postId") && !body.get("postId").isJsonNull()) {
            Models.PostRecord post = store.getPostById(body.get("postId").getAsInt());
            if (post == null) throw new IllegalArgumentException("Post not found");
            return post;
        }
        if (body.has("postIndex") && !body.get("postIndex").isJsonNull()) {
            Models.PostRecord post = store.getPostByIndex(body.get("postIndex").getAsInt());
            if (post == null) throw new IllegalArgumentException("Post not found");
            return post;
        }
        throw new IllegalArgumentException("postId or postIndex is required");
    }

    static void handleFailure(HttpExchange exchange, Exception e) throws IOException {
        if (e instanceof AuthException) {
            sendError(exchange, 401, e.getMessage());
        } else if (e instanceof IllegalArgumentException) {
            sendError(exchange, 400, e.getMessage());
        } else {
            e.printStackTrace();
            sendError(exchange, 500, "Server error");
        }
    }

    static class AuthException extends RuntimeException {
        AuthException(String message) { super(message); }
    }

    static boolean adminKeyMatches(String provided) {
        String expected = System.getenv("ADMIN_API_KEY");
        if (expected == null || expected.isBlank() || provided == null || provided.isBlank()) {
            return false;
        }
        try {
            byte[] left = MessageDigest.getInstance("SHA-256").digest(expected.getBytes(StandardCharsets.UTF_8));
            byte[] right = MessageDigest.getInstance("SHA-256").digest(provided.getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(left, right);
        } catch (Exception e) {
            return false;
        }
    }

    static class AdminResetPasswordHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String provided = exchange.getRequestHeaders().getFirst("X-Admin-Key");
                if (!adminKeyMatches(provided)) {
                    sendError(exchange, 401, "Admin authentication required");
                    return;
                }
                JsonObject body = readJson(exchange);
                String username = Validation.requireUsername(requireString(body, "username"));
                String newPassword = Validation.requirePassword(requireString(body, "newPassword"));
                String hash = PasswordHasher.hash(newPassword);
                boolean created = false;
                if (store.findUser(username) == null) {
                    if (!store.register(username, hash)) {
                        throw new IllegalArgumentException("Unable to create account");
                    }
                    created = true;
                } else {
                    store.updatePasswordHash(username, hash);
                    store.deleteSessionsForUser(username);
                }
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("username", username);
                response.put("created", created);
                response.put("message", created ? "Account created with new password" : "Password reset");
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class HealthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", true);
            response.put("status", "ok");
            response.put("storage", store.storageName().startsWith("postgresql") ? "postgresql" : "local-files");
            sendJsonResponse(exchange, 200, response);
        }
    }

    static class RegisterHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                JsonObject body = readJson(exchange);
                String username = Validation.requireUsername(requireString(body, "username"));
                String password = Validation.requirePassword(requireString(body, "password"));
                boolean created = store.register(username, PasswordHasher.hash(password));
                if (!created) {
                    sendError(exchange, 400, "Username already taken");
                    return;
                }
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("message", "User registered");
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class LoginHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                JsonObject body = readJson(exchange);
                String username = requireString(body, "username").trim();
                String password = requireString(body, "password");
                Models.UserRecord user = store.findUser(username);
                if (user == null || !PasswordHasher.verify(password, user.passwordHash)) {
                    sendError(exchange, 401, "Invalid username or password");
                    return;
                }
                if (PasswordHasher.needsRehash(user.passwordHash)) {
                    store.updatePasswordHash(username, PasswordHasher.hash(password));
                    user = store.findUser(username);
                }
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("token", issueToken(username));
                response.put("user", publicUser(user));
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class LogoutHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String header = exchange.getRequestHeaders().getFirst("Authorization");
                if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
                    store.deleteSession(header.substring(7).trim());
                }
                sendJsonResponse(exchange, 200, Map.of("success", true));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class GetUserHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            try {
                Map<String, String> params = getQueryParams(exchange.getRequestURI().getQuery());
                String username = params.get("username");
                if (username == null || username.isBlank()) {
                    throw new IllegalArgumentException("username is required");
                }
                Models.UserRecord user = store.findUser(username);
                if (user == null) {
                    sendError(exchange, 404, "User not found");
                    return;
                }
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("user", publicUser(user));
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class ListUsersHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            try {
                List<Map<String, Object>> users = new ArrayList<>();
                for (Models.UserRecord user : store.listUsers()) {
                    users.add(publicUser(user));
                }
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("users", users);
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class UpdateUserHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String username = requireAuth(exchange);
                JsonObject body = readJson(exchange);
                String requested = optionalString(body, "username");
                if (requested != null && !requested.equals(username)) {
                    throw new AuthException("You can only update your own profile");
                }
                String displayName = Validation.optionalDisplayName(optionalString(body, "displayName"));
                String profilePhoto = Validation.optionalMedia(optionalString(body, "profilePhoto"));
                store.updateUser(username, displayName, profilePhoto);
                sendJsonResponse(exchange, 200, Map.of("success", true, "message", "User updated"));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class FollowHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String follower = requireAuth(exchange);
                JsonObject body = readJson(exchange);
                String followee = Validation.requireUsername(requireString(body, "followee"));
                store.follow(follower, followee);
                sendJsonResponse(exchange, 200, Map.of("success", true, "message", "Now following"));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class UnfollowHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String follower = requireAuth(exchange);
                JsonObject body = readJson(exchange);
                String followee = Validation.requireUsername(requireString(body, "followee"));
                store.unfollow(follower, followee);
                sendJsonResponse(exchange, 200, Map.of("success", true, "message", "Unfollowed"));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class CreatePostHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String author = requireAuth(exchange);
                JsonObject body = readJson(exchange);
                String media = Validation.optionalMedia(optionalString(body, "media"));
                String text = Validation.requirePostContent(optionalString(body, "text"), media);
                Models.PostRecord post = store.addPost(author, text, media);
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("message", "Post created");
                response.put("post", publicPost(post));
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class ListPostsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            try {
                List<Map<String, Object>> posts = new ArrayList<>();
                for (Models.PostRecord post : store.listPosts()) {
                    posts.add(publicPost(post));
                }
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("posts", posts);
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class LikePostHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String username = requireAuth(exchange);
                Models.PostRecord post = resolvePost(readJson(exchange));
                store.likePost(post.id, username);
                sendJsonResponse(exchange, 200, Map.of("success", true, "message", "Post liked"));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class UnlikePostHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String username = requireAuth(exchange);
                Models.PostRecord post = resolvePost(readJson(exchange));
                store.unlikePost(post.id, username);
                sendJsonResponse(exchange, 200, Map.of("success", true, "message", "Post unliked"));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class CommentPostHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String author = requireAuth(exchange);
                JsonObject body = readJson(exchange);
                Models.PostRecord post = resolvePost(body);
                String text = Validation.requireComment(requireString(body, "text"));
                store.addComment(post.id, author, text);
                sendJsonResponse(exchange, 200, Map.of("success", true, "message", "Comment added"));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class SendMessageHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String sender = requireAuth(exchange);
                JsonObject body = readJson(exchange);
                String recipient = Validation.requireUsername(requireString(body, "recipient"));
                if (sender.equals(recipient)) {
                    throw new IllegalArgumentException("You cannot message yourself");
                }
                if (store.findUser(recipient) == null) {
                    throw new IllegalArgumentException("Recipient not found");
                }
                String text = Validation.requireMessage(requireString(body, "text"));
                store.sendMessage(sender, recipient, text);
                sendJsonResponse(exchange, 200, Map.of("success", true, "message", "Message sent"));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class GetConversationHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            try {
                String username = requireAuth(exchange);
                Map<String, String> params = getQueryParams(exchange.getRequestURI().getQuery());
                String user1 = params.get("user1");
                String user2 = params.get("user2");
                String other = params.get("with");
                if ((other == null || other.isBlank()) && user1 != null && user2 != null) {
                    if (!username.equals(user1) && !username.equals(user2)) {
                        throw new AuthException("You can only read your own conversations");
                    }
                    other = username.equals(user1) ? user2 : user1;
                }
                if (other == null || other.isBlank()) {
                    throw new IllegalArgumentException("Conversation partner is required");
                }
                List<Map<String, Object>> messages = new ArrayList<>();
                for (Models.MessageRecord message : store.getConversation(username, other)) {
                    messages.add(publicMessage(message));
                }
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("messages", messages);
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class GetContactsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            try {
                String username = requireAuth(exchange);
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("contacts", store.getContacts(username));
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class GetUnreadCountHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            try {
                String username = requireAuth(exchange);
                Map<String, String> params = getQueryParams(exchange.getRequestURI().getQuery());
                String from = params.get("from");
                int count = (from == null || from.isBlank())
                    ? store.getUnreadCount(username)
                    : store.getUnreadCountFrom(username, from);
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("success", true);
                response.put("unreadCount", count);
                sendJsonResponse(exchange, 200, response);
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class MarkReadHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            try {
                String username = requireAuth(exchange);
                JsonObject body = readJson(exchange);
                String sender = Validation.requireUsername(requireString(body, "sender"));
                store.markConversationRead(username, sender);
                sendJsonResponse(exchange, 200, Map.of("success", true));
            } catch (Exception e) {
                handleFailure(exchange, e);
            }
        }
    }

    static class UploadMediaHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "POST")) return;
            sendError(exchange, 501, "Media upload is not available in this release");
        }
    }

    static class DownloadMediaHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (handleOptionsOrReject(exchange, "GET")) return;
            sendError(exchange, 501, "Media download is not available in this release");
        }
    }
}
