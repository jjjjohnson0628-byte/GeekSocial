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
        blocks().createIndex(Indexes.ascending("blocker", "blocked"), new IndexOptions().unique(true));
        blocks().createIndex(Indexes.ascending("blocked"));
        reports().createIndex(Indexes.ascending("id"), new IndexOptions().unique(true));
        reports().createIndex(Indexes.ascending("status", "createdAt"));
        deletionRequests().createIndex(Indexes.ascending("id"), new IndexOptions().unique(true));
        deletionRequests().createIndex(Indexes.ascending("status", "createdAt"));
    }

    @Override
    public boolean register(String username, String passwordHash) {
        Document user = new Document("username", username)
            .append("displayName", username)
            .append("passwordHash", passwordHash)
            .append("profilePhoto", null)
            .append("termsAcceptedAt", 0L)
            .append("privacyAcceptedAt", 0L)
            .append("acceptedPolicyVersion", "")
            .append("banned", false);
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
        for (Document doc : posts().find(Filters.ne("hidden", true)).sort(Sorts.orderBy(Sorts.descending("createdAt"), Sorts.descending("id")))) {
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
        Document doc = posts().find(Filters.and(Filters.eq("id", id), Filters.ne("hidden", true))).first();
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
        Long accepted = doc.getLong("termsAcceptedAt");
        user.termsAcceptedAt = accepted == null ? 0L : accepted;
        Long privacyAccepted = doc.getLong("privacyAcceptedAt");
        user.privacyAcceptedAt = privacyAccepted == null ? 0L : privacyAccepted;
        user.acceptedPolicyVersion = doc.getString("acceptedPolicyVersion");
        user.banned = Boolean.TRUE.equals(doc.getBoolean("banned"));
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
                if (Boolean.TRUE.equals(commentDoc.getBoolean("hidden"))) continue;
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

    @Override
    public void acceptTerms(String username) {
        if (findUser(username) == null) throw new IllegalArgumentException("User not found");
        long now = System.currentTimeMillis();
        users().updateOne(
            Filters.eq("username", username),
            Updates.combine(
                Updates.set("termsAcceptedAt", now),
                Updates.set("privacyAcceptedAt", now),
                Updates.set("acceptedPolicyVersion", PolicyVersions.CURRENT)
            )
        );
    }

    @Override
    public boolean hasAcceptedTerms(String username) {
        return PolicyVersions.isCurrent(findUser(username));
    }

    @Override
    public void setBanned(String username, boolean banned) {
        if (findUser(username) == null) throw new IllegalArgumentException("User not found");
        users().updateOne(Filters.eq("username", username), Updates.set("banned", banned));
        if (banned) deleteSessionsForUser(username);
    }

    @Override
    public void blockUser(String blocker, String blocked) {
        if (blocker.equals(blocked)) throw new IllegalArgumentException("You cannot block yourself");
        if (findUser(blocked) == null) throw new IllegalArgumentException("User not found");
        try {
            blocks().insertOne(new Document("blocker", blocker).append("blocked", blocked));
        } catch (MongoException e) {
            if (e.getCode() != 11000) throw e;
        }
    }

    @Override
    public void unblockUser(String blocker, String blocked) {
        blocks().deleteOne(Filters.and(Filters.eq("blocker", blocker), Filters.eq("blocked", blocked)));
    }

    @Override
    public boolean isBlocked(String blocker, String blocked) {
        return blocks().find(Filters.and(Filters.eq("blocker", blocker), Filters.eq("blocked", blocked))).first() != null;
    }

    @Override
    public boolean isBlockedEitherWay(String user1, String user2) {
        return isBlocked(user1, user2) || isBlocked(user2, user1);
    }

    @Override
    public List<String> listBlocked(String blocker) {
        List<String> result = new ArrayList<>();
        for (Document doc : blocks().find(Filters.eq("blocker", blocker))) {
            result.add(doc.getString("blocked"));
        }
        return result;
    }

    @Override
    public Models.ReportRecord addReport(Models.ReportRecord report) {
        report.id = nextId("reports");
        report.status = "open";
        report.createdAt = System.currentTimeMillis();
        reports().insertOne(new Document("id", report.id)
            .append("reporter", report.reporter)
            .append("targetType", report.targetType)
            .append("targetId", report.targetId)
            .append("commentTimestamp", report.commentTimestamp)
            .append("targetUsername", report.targetUsername)
            .append("reason", report.reason)
            .append("status", report.status)
            .append("createdAt", report.createdAt));
        return report;
    }

    @Override
    public List<Models.ReportRecord> listReports() {
        List<Models.ReportRecord> result = new ArrayList<>();
        for (Document doc : reports().find().sort(Sorts.descending("createdAt"))) {
            result.add(readReport(doc));
        }
        return result;
    }

    @Override
    public void resolveReport(int reportId, String status) {
        if (reports().updateOne(Filters.eq("id", reportId), Updates.set("status", status)).getMatchedCount() == 0) {
            throw new IllegalArgumentException("Report not found");
        }
    }

    @Override
    public void hidePost(int postId) {
        if (posts().updateOne(Filters.eq("id", postId), Updates.set("hidden", true)).getMatchedCount() == 0) {
            throw new IllegalArgumentException("Post not found");
        }
    }

    @Override
    public void hideComment(int postId, long commentTimestamp) {
        Document post = posts().find(Filters.eq("id", postId)).first();
        if (post == null) throw new IllegalArgumentException("Post not found");
        posts().updateOne(
            Filters.and(Filters.eq("id", postId), Filters.eq("comments.timestamp", commentTimestamp)),
            Updates.set("comments.$.hidden", true)
        );
    }

    @Override
    public void deleteAccount(String username) {
        if (findUser(username) == null) throw new IllegalArgumentException("User not found");
        users().deleteOne(Filters.eq("username", username));
        follows().deleteMany(Filters.or(Filters.eq("follower", username), Filters.eq("followee", username)));
        posts().deleteMany(Filters.eq("author", username));
        posts().updateMany(Filters.eq("likes", username), Updates.pull("likes", username));
        posts().updateMany(Filters.eq("comments.author", username), Updates.pull("comments", new Document("author", username)));
        messages().deleteMany(Filters.or(Filters.eq("sender", username), Filters.eq("recipient", username)));
        blocks().deleteMany(Filters.or(Filters.eq("blocker", username), Filters.eq("blocked", username)));
        sessions().deleteMany(Filters.eq("username", username));
    }

    @Override
    public Models.DeletionRequestRecord addDeletionRequest(String username, String contact, String details) {
        Models.DeletionRequestRecord request = new Models.DeletionRequestRecord();
        request.id = nextId("deletionRequests");
        request.username = username;
        request.contact = contact;
        request.details = details;
        request.status = "open";
        request.createdAt = System.currentTimeMillis();
        deletionRequests().insertOne(new Document("id", request.id)
            .append("username", username)
            .append("contact", contact)
            .append("details", details)
            .append("status", request.status)
            .append("createdAt", request.createdAt));
        return request;
    }

    @Override
    public List<Models.DeletionRequestRecord> listDeletionRequests() {
        List<Models.DeletionRequestRecord> result = new ArrayList<>();
        for (Document doc : deletionRequests().find().sort(Sorts.descending("createdAt"))) {
            Models.DeletionRequestRecord request = new Models.DeletionRequestRecord();
            request.id = doc.getInteger("id");
            request.username = doc.getString("username");
            request.contact = doc.getString("contact");
            request.details = doc.getString("details");
            request.status = doc.getString("status");
            request.createdAt = doc.getLong("createdAt");
            result.add(request);
        }
        return result;
    }

    @Override
    public void resolveDeletionRequest(int requestId, String status) {
        if (deletionRequests().updateOne(Filters.eq("id", requestId), Updates.set("status", status)).getMatchedCount() == 0) {
            throw new IllegalArgumentException("Deletion request not found");
        }
    }

    private Models.ReportRecord readReport(Document doc) {
        Models.ReportRecord report = new Models.ReportRecord();
        report.id = doc.getInteger("id");
        report.reporter = doc.getString("reporter");
        report.targetType = doc.getString("targetType");
        report.targetId = doc.getInteger("targetId", 0);
        Long commentTimestamp = doc.getLong("commentTimestamp");
        report.commentTimestamp = commentTimestamp == null ? 0L : commentTimestamp;
        report.targetUsername = doc.getString("targetUsername");
        report.reason = doc.getString("reason");
        report.status = doc.getString("status");
        report.createdAt = doc.getLong("createdAt");
        return report;
    }

    private MongoCollection<Document> users() { return db.getCollection("users"); }
    private MongoCollection<Document> follows() { return db.getCollection("follows"); }
    private MongoCollection<Document> posts() { return db.getCollection("posts"); }
    private MongoCollection<Document> messages() { return db.getCollection("messages"); }
    private MongoCollection<Document> sessions() { return db.getCollection("sessions"); }
    private MongoCollection<Document> counters() { return db.getCollection("counters"); }
    private MongoCollection<Document> blocks() { return db.getCollection("blocks"); }
    private MongoCollection<Document> reports() { return db.getCollection("reports"); }
    private MongoCollection<Document> deletionRequests() { return db.getCollection("deletionRequests"); }
}
