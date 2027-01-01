import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Local JSON fallback used when DATABASE_URL is not set.
 * Files live under DATA_DIR (default: data/) and are gitignored.
 */
public class FileDataStore implements DataStore {
    private final File dir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Object lock = new Object();

    private Map<String, Models.UserRecord> users = new LinkedHashMap<>();
    private List<Models.PostRecord> posts = new ArrayList<>();
    private List<Models.MessageRecord> messages = new ArrayList<>();
    private Map<String, Models.SessionRecord> sessions = new LinkedHashMap<>();
    private int nextPostId = 1;
    private int nextMessageId = 1;

    public FileDataStore(File dir) {
        this.dir = dir;
    }

    @Override
    public void init() {
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("Unable to create data directory: " + dir);
        }
        synchronized (lock) {
            users = readMap("users.json", new TypeToken<Map<String, Models.UserRecord>>(){}.getType());
            posts = readList("posts.json", new TypeToken<List<Models.PostRecord>>(){}.getType());
            messages = readList("messages.json", new TypeToken<List<Models.MessageRecord>>(){}.getType());
            sessions = readMap("sessions.json", new TypeToken<Map<String, Models.SessionRecord>>(){}.getType());
            for (Models.UserRecord user : users.values()) {
                if (user.followers == null) user.followers = new ArrayList<>();
                if (user.following == null) user.following = new ArrayList<>();
                if (user.displayName == null) user.displayName = user.username;
            }
            for (Models.PostRecord post : posts) {
                if (post.likes == null) post.likes = new ArrayList<>();
                if (post.comments == null) post.comments = new ArrayList<>();
                if (post.id >= nextPostId) nextPostId = post.id + 1;
            }
            for (Models.MessageRecord message : messages) {
                if (message.id >= nextMessageId) nextMessageId = message.id + 1;
            }
            // Assign ids to legacy posts that were stored without them.
            boolean changed = false;
            for (Models.PostRecord post : posts) {
                if (post.id <= 0) {
                    post.id = nextPostId++;
                    changed = true;
                }
            }
            if (changed) savePosts();
        }
    }

    @Override
    public boolean register(String username, String passwordHash) {
        synchronized (lock) {
            if (users.containsKey(username)) return false;
            Models.UserRecord user = new Models.UserRecord();
            user.username = username;
            user.displayName = username;
            user.passwordHash = passwordHash;
            users.put(username, user);
            saveUsers();
            return true;
        }
    }

    @Override
    public Models.UserRecord findUser(String username) {
        synchronized (lock) {
            Models.UserRecord user = users.get(username);
            return user == null ? null : copyUser(user);
        }
    }

    @Override
    public void updatePasswordHash(String username, String passwordHash) {
        synchronized (lock) {
            Models.UserRecord user = users.get(username);
            if (user != null) {
                user.passwordHash = passwordHash;
                saveUsers();
            }
        }
    }

    @Override
    public void updateUser(String username, String displayName, String profilePhoto) {
        synchronized (lock) {
            Models.UserRecord user = users.get(username);
            if (user == null) {
                throw new IllegalArgumentException("User not found");
            }
            if (displayName != null) user.displayName = displayName;
            if (profilePhoto != null) user.profilePhoto = profilePhoto;
            saveUsers();
        }
    }

    @Override
    public List<Models.UserRecord> listUsers() {
        synchronized (lock) {
            List<Models.UserRecord> copy = new ArrayList<>();
            for (Models.UserRecord user : users.values()) {
                copy.add(copyUser(user));
            }
            return copy;
        }
    }

    @Override
    public void follow(String follower, String followee) {
        synchronized (lock) {
            Models.UserRecord a = users.get(follower);
            Models.UserRecord b = users.get(followee);
            if (a == null || b == null) {
                throw new IllegalArgumentException("User not found");
            }
            if (follower.equals(followee)) {
                throw new IllegalArgumentException("You cannot follow yourself");
            }
            if (!a.following.contains(followee)) a.following.add(followee);
            if (!b.followers.contains(follower)) b.followers.add(follower);
            saveUsers();
        }
    }

    @Override
    public void unfollow(String follower, String followee) {
        synchronized (lock) {
            Models.UserRecord a = users.get(follower);
            Models.UserRecord b = users.get(followee);
            if (a == null || b == null) {
                throw new IllegalArgumentException("User not found");
            }
            a.following.remove(followee);
            b.followers.remove(follower);
            saveUsers();
        }
    }

    @Override
    public Models.PostRecord addPost(String author, String text, String media) {
        synchronized (lock) {
            Models.PostRecord post = new Models.PostRecord();
            post.id = nextPostId++;
            post.author = author;
            post.text = text;
            post.media = media;
            post.timestamp = System.currentTimeMillis();
            posts.add(0, post);
            savePosts();
            return copyPost(post);
        }
    }

    @Override
    public List<Models.PostRecord> listPosts() {
        synchronized (lock) {
            List<Models.PostRecord> copy = new ArrayList<>();
            for (Models.PostRecord post : posts) {
                copy.add(copyPost(post));
            }
            return copy;
        }
    }

    @Override
    public Models.PostRecord getPostByIndex(int index) {
        synchronized (lock) {
            if (index < 0 || index >= posts.size()) return null;
            return copyPost(posts.get(index));
        }
    }

    @Override
    public Models.PostRecord getPostById(int id) {
        synchronized (lock) {
            for (Models.PostRecord post : posts) {
                if (post.id == id) return copyPost(post);
            }
            return null;
        }
    }

    @Override
    public void likePost(int postId, String username) {
        synchronized (lock) {
            Models.PostRecord post = requirePost(postId);
            if (!post.likes.contains(username)) {
                post.likes.add(username);
                savePosts();
            }
        }
    }

    @Override
    public void unlikePost(int postId, String username) {
        synchronized (lock) {
            Models.PostRecord post = requirePost(postId);
            post.likes.remove(username);
            savePosts();
        }
    }

    @Override
    public void addComment(int postId, String author, String text) {
        synchronized (lock) {
            Models.PostRecord post = requirePost(postId);
            Models.CommentRecord comment = new Models.CommentRecord();
            comment.author = author;
            comment.text = text;
            comment.timestamp = System.currentTimeMillis();
            post.comments.add(comment);
            savePosts();
        }
    }

    @Override
    public Models.MessageRecord sendMessage(String sender, String recipient, String text) {
        synchronized (lock) {
            Models.MessageRecord message = new Models.MessageRecord();
            message.id = nextMessageId++;
            message.sender = sender;
            message.recipient = recipient;
            message.text = text;
            message.timestamp = System.currentTimeMillis();
            message.read = false;
            messages.add(message);
            saveMessages();
            return message;
        }
    }

    @Override
    public List<Models.MessageRecord> getConversation(String user1, String user2) {
        synchronized (lock) {
            List<Models.MessageRecord> convo = new ArrayList<>();
            for (Models.MessageRecord message : messages) {
                if ((message.sender.equals(user1) && message.recipient.equals(user2))
                    || (message.sender.equals(user2) && message.recipient.equals(user1))) {
                    convo.add(message);
                }
            }
            return convo;
        }
    }

    @Override
    public Set<String> getContacts(String username) {
        synchronized (lock) {
            Set<String> contacts = new HashSet<>();
            for (Models.MessageRecord message : messages) {
                if (message.sender.equals(username)) contacts.add(message.recipient);
                if (message.recipient.equals(username)) contacts.add(message.sender);
            }
            return contacts;
        }
    }

    @Override
    public int getUnreadCount(String username) {
        synchronized (lock) {
            int count = 0;
            for (Models.MessageRecord message : messages) {
                if (message.recipient.equals(username) && !message.read) count++;
            }
            return count;
        }
    }

    @Override
    public int getUnreadCountFrom(String recipient, String sender) {
        synchronized (lock) {
            int count = 0;
            for (Models.MessageRecord message : messages) {
                if (message.recipient.equals(recipient) && message.sender.equals(sender) && !message.read) {
                    count++;
                }
            }
            return count;
        }
    }

    @Override
    public void markConversationRead(String recipient, String sender) {
        synchronized (lock) {
            boolean changed = false;
            for (Models.MessageRecord message : messages) {
                if (message.recipient.equals(recipient) && message.sender.equals(sender) && !message.read) {
                    message.read = true;
                    changed = true;
                }
            }
            if (changed) saveMessages();
        }
    }

    @Override
    public void saveSession(String token, String username, long expiresAt) {
        synchronized (lock) {
            Models.SessionRecord session = new Models.SessionRecord();
            session.token = token;
            session.username = username;
            session.expiresAt = expiresAt;
            sessions.put(token, session);
            saveSessions();
        }
    }

    @Override
    public Models.SessionRecord findSession(String token) {
        synchronized (lock) {
            Models.SessionRecord session = sessions.get(token);
            if (session == null) return null;
            if (session.expiresAt < System.currentTimeMillis()) {
                sessions.remove(token);
                saveSessions();
                return null;
            }
            return session;
        }
    }

    @Override
    public void deleteSession(String token) {
        synchronized (lock) {
            sessions.remove(token);
            saveSessions();
        }
    }

    @Override
    public void deleteSessionsForUser(String username) {
        synchronized (lock) {
            sessions.entrySet().removeIf(entry -> username.equals(entry.getValue().username));
            saveSessions();
        }
    }

    @Override
    public String storageName() {
        return "local-files:" + dir.getAbsolutePath();
    }

    private Models.PostRecord requirePost(int postId) {
        for (Models.PostRecord post : posts) {
            if (post.id == postId) return post;
        }
        throw new IllegalArgumentException("Post not found");
    }

    private Models.UserRecord copyUser(Models.UserRecord user) {
        Models.UserRecord copy = new Models.UserRecord();
        copy.username = user.username;
        copy.displayName = user.displayName;
        copy.passwordHash = user.passwordHash;
        copy.profilePhoto = user.profilePhoto;
        copy.followers = new ArrayList<>(user.followers);
        copy.following = new ArrayList<>(user.following);
        return copy;
    }

    private Models.PostRecord copyPost(Models.PostRecord post) {
        Models.PostRecord copy = new Models.PostRecord();
        copy.id = post.id;
        copy.author = post.author;
        copy.text = post.text;
        copy.media = post.media;
        copy.timestamp = post.timestamp;
        copy.likes = new ArrayList<>(post.likes);
        copy.comments = new ArrayList<>(post.comments);
        return copy;
    }

    private <T> Map<String, T> readMap(String name, Type type) {
        File file = new File(dir, name);
        if (!file.exists()) return new LinkedHashMap<>();
        try (Reader reader = new FileReader(file)) {
            Map<String, T> loaded = gson.fromJson(reader, type);
            return loaded == null ? new LinkedHashMap<>() : loaded;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to read " + file, e);
        }
    }

    private <T> List<T> readList(String name, Type type) {
        File file = new File(dir, name);
        if (!file.exists()) return new ArrayList<>();
        try (Reader reader = new FileReader(file)) {
            List<T> loaded = gson.fromJson(reader, type);
            return loaded == null ? new ArrayList<>() : loaded;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to read " + file, e);
        }
    }

    private void saveUsers() { write("users.json", users); }
    private void savePosts() { write("posts.json", posts); }
    private void saveMessages() { write("messages.json", messages); }
    private void saveSessions() { write("sessions.json", sessions); }

    private void write(String name, Object value) {
        File file = new File(dir, name);
        File tmp = new File(dir, name + ".tmp");
        try (Writer writer = new FileWriter(tmp)) {
            gson.toJson(value, writer);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to write " + file, e);
        }
        if (file.exists() && !file.delete()) {
            throw new IllegalStateException("Failed to replace " + file);
        }
        if (!tmp.renameTo(file)) {
            throw new IllegalStateException("Failed to replace " + file);
        }
    }
}
