import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Permanent storage for Render / Neon / Supabase using DATABASE_URL.
 */
public class PostgresDataStore implements DataStore {
    private final String jdbcUrl;
    private final Properties props = new Properties();

    public PostgresDataStore(String databaseUrl) {
        ParsedUrl parsed = parseDatabaseUrl(databaseUrl);
        this.jdbcUrl = parsed.jdbcUrl;
        if (parsed.user != null) props.setProperty("user", parsed.user);
        if (parsed.password != null) props.setProperty("password", parsed.password);
        props.setProperty("sslmode", parsed.sslMode);
    }

    @Override
    public void init() {
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("PostgreSQL JDBC driver is missing from lib/", e);
        }
        try (Connection conn = connect(); Statement st = conn.createStatement()) {
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS users (
                  username TEXT PRIMARY KEY,
                  display_name TEXT NOT NULL,
                  password_hash TEXT NOT NULL,
                  profile_photo TEXT
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS follows (
                  follower TEXT NOT NULL REFERENCES users(username) ON DELETE CASCADE,
                  followee TEXT NOT NULL REFERENCES users(username) ON DELETE CASCADE,
                  PRIMARY KEY (follower, followee)
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS posts (
                  id SERIAL PRIMARY KEY,
                  author TEXT NOT NULL REFERENCES users(username),
                  text TEXT NOT NULL DEFAULT '',
                  media TEXT,
                  created_at BIGINT NOT NULL
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS likes (
                  post_id INTEGER NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
                  username TEXT NOT NULL REFERENCES users(username) ON DELETE CASCADE,
                  PRIMARY KEY (post_id, username)
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS comments (
                  id SERIAL PRIMARY KEY,
                  post_id INTEGER NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
                  author TEXT NOT NULL REFERENCES users(username),
                  text TEXT NOT NULL,
                  created_at BIGINT NOT NULL
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS messages (
                  id SERIAL PRIMARY KEY,
                  sender TEXT NOT NULL REFERENCES users(username),
                  recipient TEXT NOT NULL REFERENCES users(username),
                  text TEXT NOT NULL,
                  created_at BIGINT NOT NULL,
                  read BOOLEAN NOT NULL DEFAULT FALSE
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS sessions (
                  token TEXT PRIMARY KEY,
                  username TEXT NOT NULL REFERENCES users(username) ON DELETE CASCADE,
                  expires_at BIGINT NOT NULL
                )
                """);
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to initialize PostgreSQL schema", e);
        }
    }

    @Override
    public boolean register(String username, String passwordHash) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO users(username, display_name, password_hash) VALUES (?,?,?)")) {
            ps.setString(1, username);
            ps.setString(2, username);
            ps.setString(3, passwordHash);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) return false;
            throw wrap(e);
        }
    }

    @Override
    public Models.UserRecord findUser(String username) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT username, display_name, password_hash, profile_photo FROM users WHERE username=?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Models.UserRecord user = readUser(rs);
                loadFollows(conn, user);
                return user;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void updatePasswordHash(String username, String passwordHash) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement("UPDATE users SET password_hash=? WHERE username=?")) {
            ps.setString(1, passwordHash);
            ps.setString(2, username);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void updateUser(String username, String displayName, String profilePhoto) {
        Models.UserRecord existing = findUser(username);
        if (existing == null) throw new IllegalArgumentException("User not found");
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "UPDATE users SET display_name=?, profile_photo=? WHERE username=?")) {
            ps.setString(1, displayName != null ? displayName : existing.displayName);
            ps.setString(2, profilePhoto != null ? profilePhoto : existing.profilePhoto);
            ps.setString(3, username);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public List<Models.UserRecord> listUsers() {
        List<Models.UserRecord> users = new ArrayList<>();
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT username, display_name, password_hash, profile_photo FROM users ORDER BY username");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                users.add(readUser(rs));
            }
            for (Models.UserRecord user : users) {
                loadFollows(conn, user);
            }
            return users;
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void follow(String follower, String followee) {
        if (follower.equals(followee)) throw new IllegalArgumentException("You cannot follow yourself");
        if (findUser(follower) == null || findUser(followee) == null) {
            throw new IllegalArgumentException("User not found");
        }
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO follows(follower, followee) VALUES (?,?) ON CONFLICT DO NOTHING")) {
            ps.setString(1, follower);
            ps.setString(2, followee);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void unfollow(String follower, String followee) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "DELETE FROM follows WHERE follower=? AND followee=?")) {
            ps.setString(1, follower);
            ps.setString(2, followee);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public Models.PostRecord addPost(String author, String text, String media) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO posts(author, text, media, created_at) VALUES (?,?,?,?) RETURNING id")) {
            ps.setString(1, author);
            ps.setString(2, text);
            ps.setString(3, media);
            ps.setLong(4, System.currentTimeMillis());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return getPostById(rs.getInt(1));
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public List<Models.PostRecord> listPosts() {
        List<Models.PostRecord> posts = new ArrayList<>();
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT id, author, text, media, created_at FROM posts ORDER BY created_at DESC, id DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                posts.add(readPost(rs));
            }
            for (Models.PostRecord post : posts) {
                loadPostExtras(conn, post);
            }
            return posts;
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public Models.PostRecord getPostByIndex(int index) {
        List<Models.PostRecord> posts = listPosts();
        if (index < 0 || index >= posts.size()) return null;
        return posts.get(index);
    }

    @Override
    public Models.PostRecord getPostById(int id) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT id, author, text, media, created_at FROM posts WHERE id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Models.PostRecord post = readPost(rs);
                loadPostExtras(conn, post);
                return post;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void likePost(int postId, String username) {
        if (getPostById(postId) == null) throw new IllegalArgumentException("Post not found");
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO likes(post_id, username) VALUES (?,?) ON CONFLICT DO NOTHING")) {
            ps.setInt(1, postId);
            ps.setString(2, username);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void unlikePost(int postId, String username) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM likes WHERE post_id=? AND username=?")) {
            ps.setInt(1, postId);
            ps.setString(2, username);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void addComment(int postId, String author, String text) {
        if (getPostById(postId) == null) throw new IllegalArgumentException("Post not found");
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO comments(post_id, author, text, created_at) VALUES (?,?,?,?)")) {
            ps.setInt(1, postId);
            ps.setString(2, author);
            ps.setString(3, text);
            ps.setLong(4, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public Models.MessageRecord sendMessage(String sender, String recipient, String text) {
        if (findUser(recipient) == null) throw new IllegalArgumentException("Recipient not found");
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO messages(sender, recipient, text, created_at, read) VALUES (?,?,?,?,FALSE) RETURNING id, created_at")) {
            ps.setString(1, sender);
            ps.setString(2, recipient);
            ps.setString(3, text);
            long now = System.currentTimeMillis();
            ps.setLong(4, now);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Models.MessageRecord message = new Models.MessageRecord();
                message.id = rs.getInt(1);
                message.sender = sender;
                message.recipient = recipient;
                message.text = text;
                message.timestamp = rs.getLong(2);
                message.read = false;
                return message;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public List<Models.MessageRecord> getConversation(String user1, String user2) {
        List<Models.MessageRecord> convo = new ArrayList<>();
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT id, sender, recipient, text, created_at, read FROM messages "
                     + "WHERE (sender=? AND recipient=?) OR (sender=? AND recipient=?) "
                     + "ORDER BY created_at ASC, id ASC")) {
            ps.setString(1, user1);
            ps.setString(2, user2);
            ps.setString(3, user2);
            ps.setString(4, user1);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) convo.add(readMessage(rs));
            }
            return convo;
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public Set<String> getContacts(String username) {
        Set<String> contacts = new HashSet<>();
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT sender, recipient FROM messages WHERE sender=? OR recipient=?")) {
            ps.setString(1, username);
            ps.setString(2, username);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String sender = rs.getString(1);
                    String recipient = rs.getString(2);
                    contacts.add(sender.equals(username) ? recipient : sender);
                }
            }
            return contacts;
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public int getUnreadCount(String username) {
        return countUnread("SELECT COUNT(*) FROM messages WHERE recipient=? AND read=FALSE", username, null);
    }

    @Override
    public int getUnreadCountFrom(String recipient, String sender) {
        return countUnread(
            "SELECT COUNT(*) FROM messages WHERE recipient=? AND sender=? AND read=FALSE",
            recipient, sender);
    }

    @Override
    public void markConversationRead(String recipient, String sender) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "UPDATE messages SET read=TRUE WHERE recipient=? AND sender=? AND read=FALSE")) {
            ps.setString(1, recipient);
            ps.setString(2, sender);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void saveSession(String token, String username, long expiresAt) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO sessions(token, username, expires_at) VALUES (?,?,?)")) {
            ps.setString(1, token);
            ps.setString(2, username);
            ps.setLong(3, expiresAt);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public Models.SessionRecord findSession(String token) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT token, username, expires_at FROM sessions WHERE token=?")) {
            ps.setString(1, token);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Models.SessionRecord session = new Models.SessionRecord();
                session.token = rs.getString(1);
                session.username = rs.getString(2);
                session.expiresAt = rs.getLong(3);
                if (session.expiresAt < System.currentTimeMillis()) {
                    deleteSession(token);
                    return null;
                }
                return session;
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void deleteSession(String token) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM sessions WHERE token=?")) {
            ps.setString(1, token);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public void deleteSessionsForUser(String username) {
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM sessions WHERE username=?")) {
            ps.setString(1, username);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    @Override
    public String storageName() {
        return "postgresql";
    }

    private int countUnread(String sql, String first, String second) {
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, first);
            if (second != null) ps.setString(2, second);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            throw wrap(e);
        }
    }

    private void loadFollows(Connection conn, Models.UserRecord user) throws SQLException {
        try (PreparedStatement followers = conn.prepareStatement("SELECT follower FROM follows WHERE followee=?");
             PreparedStatement following = conn.prepareStatement("SELECT followee FROM follows WHERE follower=?")) {
            followers.setString(1, user.username);
            try (ResultSet rs = followers.executeQuery()) {
                while (rs.next()) user.followers.add(rs.getString(1));
            }
            following.setString(1, user.username);
            try (ResultSet rs = following.executeQuery()) {
                while (rs.next()) user.following.add(rs.getString(1));
            }
        }
    }

    private void loadPostExtras(Connection conn, Models.PostRecord post) throws SQLException {
        try (PreparedStatement likes = conn.prepareStatement("SELECT username FROM likes WHERE post_id=?");
             PreparedStatement comments = conn.prepareStatement(
                 "SELECT author, text, created_at FROM comments WHERE post_id=? ORDER BY created_at ASC, id ASC")) {
            likes.setInt(1, post.id);
            try (ResultSet rs = likes.executeQuery()) {
                while (rs.next()) post.likes.add(rs.getString(1));
            }
            comments.setInt(1, post.id);
            try (ResultSet rs = comments.executeQuery()) {
                while (rs.next()) {
                    Models.CommentRecord comment = new Models.CommentRecord();
                    comment.author = rs.getString(1);
                    comment.text = rs.getString(2);
                    comment.timestamp = rs.getLong(3);
                    post.comments.add(comment);
                }
            }
        }
    }

    private Models.UserRecord readUser(ResultSet rs) throws SQLException {
        Models.UserRecord user = new Models.UserRecord();
        user.username = rs.getString("username");
        user.displayName = rs.getString("display_name");
        user.passwordHash = rs.getString("password_hash");
        user.profilePhoto = rs.getString("profile_photo");
        return user;
    }

    private Models.PostRecord readPost(ResultSet rs) throws SQLException {
        Models.PostRecord post = new Models.PostRecord();
        post.id = rs.getInt("id");
        post.author = rs.getString("author");
        post.text = rs.getString("text");
        post.media = rs.getString("media");
        post.timestamp = rs.getLong("created_at");
        return post;
    }

    private Models.MessageRecord readMessage(ResultSet rs) throws SQLException {
        Models.MessageRecord message = new Models.MessageRecord();
        message.id = rs.getInt("id");
        message.sender = rs.getString("sender");
        message.recipient = rs.getString("recipient");
        message.text = rs.getString("text");
        message.timestamp = rs.getLong("created_at");
        message.read = rs.getBoolean("read");
        return message;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, props);
    }

    private static RuntimeException wrap(SQLException e) {
        return new IllegalStateException("Database error", e);
    }

    static ParsedUrl parseDatabaseUrl(String databaseUrl) {
        if (databaseUrl == null || databaseUrl.isBlank()) {
            throw new IllegalArgumentException("DATABASE_URL is empty");
        }
        String raw = databaseUrl.trim();
        ParsedUrl parsed = new ParsedUrl();
        parsed.sslMode = raw.contains("localhost") || raw.contains("127.0.0.1") ? "disable" : "require";
        if (raw.startsWith("jdbc:postgresql:")) {
            parsed.jdbcUrl = raw;
            return parsed;
        }
        String normalized = raw.replaceFirst("^postgres://", "postgresql://");
        URI uri = URI.create(normalized);
        String userInfo = uri.getUserInfo();
        if (userInfo != null) {
            String[] parts = userInfo.split(":", 2);
            parsed.user = urlDecode(parts[0]);
            if (parts.length > 1) parsed.password = urlDecode(parts[1]);
        }
        String host = uri.getHost();
        int port = uri.getPort() > 0 ? uri.getPort() : 5432;
        String db = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
        parsed.jdbcUrl = "jdbc:postgresql://" + host + ":" + port + "/" + db;
        if (uri.getQuery() != null && uri.getQuery().contains("sslmode=")) {
            for (String pair : uri.getQuery().split("&")) {
                String[] kv = pair.split("=", 2);
                if (kv.length == 2 && kv[0].equals("sslmode")) {
                    parsed.sslMode = kv[1];
                }
            }
        }
        return parsed;
    }

    private static String urlDecode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    static class ParsedUrl {
        String jdbcUrl;
        String user;
        String password;
        String sslMode;
    }
}
