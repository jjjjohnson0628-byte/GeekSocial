import com.mongodb.MongoException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import org.bson.Document;
import org.bson.conversions.Bson;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Permanent storage for MongoDB Atlas using MONGODB_URI.
 */
public class MongoDataStore implements DataStore {
    private final String uri;
    private final String dbName;
    private MongoClient client;
    private MongoDatabase db;

    public MongoDataStore(String uri, String dbName) {
        if (uri == null || uri.isBlank()) {
            throw new IllegalArgumentException("MONGODB_URI is empty");
        }
        this.uri = uri.trim();
        this.dbName = (dbName == null || dbName.isBlank()) ? "geeksocial" : dbName.trim();
    }

    @Override
    public void init() {
        client = MongoClients.create(uri);
        db = client.getDatabase(dbName);
        db.runCommand(new Document("ping", 1));

        users().createIndex(Indexes.ascending("username"), new IndexOptions().unique(true));
        follows().createIndex(Indexes.ascending("follower", "followee"), new IndexOptions().unique(true));
        follows().createIndex(Indexes.ascending("followee"));
        posts().createIndex(Indexes.ascending("id"), new IndexOptions().unique(true));
        posts().createIndex(Indexes.descending("createdAt", "id"));
        posts().createIndex(Indexes.ascending("author"));
        messages().createIndex(Indexes.ascending("id"), new IndexOptions().unique(true));
        messages().createIndex(Indexes.ascending("sender", "recipient", "createdAt"));
        messages().createIndex(Indexes.ascending("recipient", "read"));
        sessions().createIndex(Indexes.ascending("token"), new IndexOptions().unique(true));
        sessions().createIndex(Indexes.ascending("username"));
        sessions().createIndex(Indexes.ascending("expiresAt"));
    }

    @Override
    public boolean register(String username, String passwordHash) {
        Document user = new Document("username", username)
            .append("displayName", username)
            .append("passwordHash", passwordHash)
            .append("profilePhoto", null);
        try {
            users().insertOne(user);
            return true;
        } catch (MongoException e) {
            if (e.getCode() == 11000) return false;
            throw e;
        }
    }

    @Override
    public Models.UserRecord findUser(String username) {
        Document doc = users().find(Filters.eq("username", username)).first();
        if (doc == null) return null;
        Models.UserRecord user = readUser(doc);
        loadFollows(user);
        return user;
    }

    @Override
    public void updatePasswordHash(String username, String passwordHash) {
        users().updateOne(Filters.eq("username", username), Updates.set("passwordHash", passwordHash));
    }

    @Override
    public void updateUser(String username, String displayName, String profilePhoto) {
        if (findUser(username) == null) throw new IllegalArgumentException("User not found");
        List<Bson> updates = new ArrayList<>();
        if (displayName != null) updates.add(Updates.set("displayName", displayName));
        if (profilePhoto != null) updates.add(Updates.set("profilePhoto", profilePhoto));
        if (!updates.isEmpty()) {
            users().updateOne(Filters.eq("username", username), Updates.combine(updates));
        }
    }

    @Override
    public List<Models.UserRecord> listUsers() {
        List<Models.UserRecord> result = new ArrayList<>();
        for (Document doc : users().find().sort(Sorts.ascending("username"))) {
            Models.UserRecord user = readUser(doc);
            loadFollows(user);
            result.add(user);
        }
        return result;
    }

    @Override
    public void follow(String follower, String followee) {
        if (follower.equals(followee)) throw new IllegalArgumentException("You cannot follow yourself");
        if (findUser(follower) == null || findUser(followee) == null) {
            throw new IllegalArgumentException("User not found");
        }
        try {
            follows().insertOne(new Document("follower", follower).append("followee", followee));
        } catch (MongoException e) {
            if (e.getCode() != 11000) throw e;
        }
    }

    @Override
    public void unfollow(String follower, String followee) {
        follows().deleteOne(Filters.and(Filters.eq("follower", follower), Filters.eq("followee", followee)));
    }

    @Override
    public Models.PostRecord addPost(String author, String text, String media) {
        int id = nextId("posts");
        Document post = new Document("id", id)
            .append("author", author)
            .append("text", text)
            .append("media", media)
            .append("createdAt", System.currentTimeMillis())
            .append("likes", new ArrayList<String>())
            .append("comments", new ArrayList<Document>());
        posts().insertOne(post);
        return readPost(post);
    }

    @Override
    public List<Models.PostRecord> listPosts() {
        List<Models.PostRecord> result = new ArrayList<>();
        for (Document doc : posts().find().sort(Sorts.orderBy(Sorts.descending("createdAt"), Sorts.descending("id")))) {
            result.add(readPost(doc));
        }
        return result;
    }

    @Override
    public Models.PostRecord getPostByIndex(int index) {
        List<Models.PostRecord> all = listPosts();
        if (index < 0 || index >= all.size()) return null;
        return all.get(index);
    }

    @Override
    public Models.PostRecord getPostById(int id) {
        Document doc = posts().find(Filters.eq("id", id)).first();
        return doc == null ? null : readPost(doc);
    }

    @Override
    public void likePost(int postId, String username) {
        if (getPostById(postId) == null) throw new IllegalArgumentException("Post not found");
        posts().updateOne(Filters.eq("id", postId), Updates.addToSet("likes", username));
    }

    @Override
    public void unlikePost(int postId, String username) {
        posts().updateOne(Filters.eq("id", postId), Updates.pull("likes", username));
    }

    @Override
    public void addComment(int postId, String author, String text) {
        if (getPostById(postId) == null) throw new IllegalArgumentException("Post not found");
        Document comment = new Document("author", author)
            .append("text", text)
            .append("timestamp", System.currentTimeMillis());
        posts().updateOne(Filters.eq("id", postId), Updates.push("comments", comment));
    }

    @Override
    public Models.MessageRecord sendMessage(String sender, String recipient, String text) {
        if (findUser(recipient) == null) throw new IllegalArgumentException("Recipient not found");
        Models.MessageRecord message = new Models.MessageRecord();
        message.id = nextId("messages");
        message.sender = sender;
        message.recipient = recipient;
        message.text = text;
        message.timestamp = System.currentTimeMillis();
        message.read = false;
        messages().insertOne(new Document("id", message.id)
            .append("sender", sender)
            .append("recipient", recipient)
            .append("text", text)
            .append("createdAt", message.timestamp)
            .append("read", false));
        return message;
    }

    @Override
    public List<Models.MessageRecord> getConversation(String user1, String user2) {
        Bson filter = Filters.or(
            Filters.and(Filters.eq("sender", user1), Filters.eq("recipient", user2)),
            Filters.and(Filters.eq("sender", user2), Filters.eq("recipient", user1))
        );
        List<Models.MessageRecord> convo = new ArrayList<>();
        for (Document doc : messages().find(filter).sort(Sorts.orderBy(Sorts.ascending("createdAt"), Sorts.ascending("id")))) {
            convo.add(readMessage(doc));
        }
        return convo;
    }

    @Override
    public Set<String> getContacts(String username) {
        Set<String> contacts = new HashSet<>();
        Bson filter = Filters.or(Filters.eq("sender", username), Filters.eq("recipient", username));
        for (Document doc : messages().find(filter)) {
            String sender = doc.getString("sender");
            String recipient = doc.getString("recipient");
            contacts.add(username.equals(sender) ? recipient : sender);
        }
        return contacts;
    }

    @Override
    public int getUnreadCount(String username) {
        return (int) messages().countDocuments(Filters.and(Filters.eq("recipient", username), Filters.eq("read", false)));
    }

    @Override
    public int getUnreadCountFrom(String recipient, String sender) {
        return (int) messages().countDocuments(Filters.and(
            Filters.eq("recipient", recipient),
            Filters.eq("sender", sender),
            Filters.eq("read", false)
        ));
    }

    @Override
    public void markConversationRead(String recipient, String sender) {
        messages().updateMany(
            Filters.and(Filters.eq("recipient", recipient), Filters.eq("sender", sender), Filters.eq("read", false)),
            Updates.set("read", true)
        );
    }

    @Override
    public void saveSession(String token, String username, long expiresAt) {
        sessions().insertOne(new Document("token", token).append("username", username).append("expiresAt", expiresAt));
    }

    @Override
    public Models.SessionRecord findSession(String token) {
        Document doc = sessions().find(Filters.eq("token", token)).first();
        if (doc == null) return null;
        Models.SessionRecord session = new Models.SessionRecord();
        session.token = doc.getString("token");
        session.username = doc.getString("username");
        session.expiresAt = doc.getLong("expiresAt");
        if (session.expiresAt < System.currentTimeMillis()) {
            deleteSession(token);
            return null;
        }
        return session;
    }

    @Override
    public void deleteSession(String token) {
        sessions().deleteOne(Filters.eq("token", token));
    }

    @Override
    public void deleteSessionsForUser(String username) {
        sessions().deleteMany(Filters.eq("username", username));
    }

    @Override
    public String storageName() {
        return "mongodb";
    }

    private int nextId(String name) {
        Document updated = counters().findOneAndUpdate(
            Filters.eq("_id", name),
            Updates.inc("seq", 1),
            new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER)
        );
        return updated.getInteger("seq");
    }

    private void loadFollows(Models.UserRecord user) {
        for (Document doc : follows().find(Filters.eq("followee", user.username))) {
            user.followers.add(doc.getString("follower"));
        }
        for (Document doc : follows().find(Filters.eq("follower", user.username))) {
            user.following.add(doc.getString("followee"));
        }
    }

    private Models.UserRecord readUser(Document doc) {
        Models.UserRecord user = new Models.UserRecord();
        user.username = doc.getString("username");
        user.displayName = doc.getString("displayName");
        user.passwordHash = doc.getString("passwordHash");
        user.profilePhoto = doc.getString("profilePhoto");
        return user;
    }

    @SuppressWarnings("unchecked")
    private Models.PostRecord readPost(Document doc) {
        Models.PostRecord post = new Models.PostRecord();
        post.id = doc.getInteger("id");
        post.author = doc.getString("author");
        post.text = doc.getString("text");
        post.media = doc.getString("media");
        post.timestamp = doc.getLong("createdAt");
        List<String> likes = (List<String>) doc.get("likes");
        if (likes != null) post.likes.addAll(likes);
        List<Document> comments = (List<Document>) doc.get("comments");
        if (comments != null) {
            for (Document commentDoc : comments) {
                Models.CommentRecord comment = new Models.CommentRecord();
                comment.author = commentDoc.getString("author");
                comment.text = commentDoc.getString("text");
                comment.timestamp = commentDoc.getLong("timestamp");
                post.comments.add(comment);
            }
        }
        return post;
    }

    private Models.MessageRecord readMessage(Document doc) {
        Models.MessageRecord message = new Models.MessageRecord();
        message.id = doc.getInteger("id");
        message.sender = doc.getString("sender");
        message.recipient = doc.getString("recipient");
        message.text = doc.getString("text");
        message.timestamp = doc.getLong("createdAt");
        message.read = Boolean.TRUE.equals(doc.getBoolean("read"));
        return message;
    }

    private MongoCollection<Document> users() { return db.getCollection("users"); }
    private MongoCollection<Document> follows() { return db.getCollection("follows"); }
    private MongoCollection<Document> posts() { return db.getCollection("posts"); }
    private MongoCollection<Document> messages() { return db.getCollection("messages"); }
    private MongoCollection<Document> sessions() { return db.getCollection("sessions"); }
    private MongoCollection<Document> counters() { return db.getCollection("counters"); }
}
