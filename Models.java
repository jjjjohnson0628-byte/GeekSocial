import java.util.ArrayList;
import java.util.List;

public final class Models {
    private Models() {}

    public static class UserRecord {
        public String username;
        public String displayName;
        public String passwordHash;
        public String profilePhoto;
        public long termsAcceptedAt;
        public long privacyAcceptedAt;
        public String acceptedPolicyVersion;
        public boolean banned;
        public List<String> followers = new ArrayList<>();
        public List<String> following = new ArrayList<>();
    }

    public static class PostRecord {
        public int id;
        public String author;
        public String text;
        public String media;
        public long timestamp;
        public boolean hidden;
        public List<String> likes = new ArrayList<>();
        public List<CommentRecord> comments = new ArrayList<>();
    }

    public static class CommentRecord {
        public String author;
        public String text;
        public long timestamp;
        public boolean hidden;
    }

    public static class MessageRecord {
        public int id;
        public String sender;
        public String recipient;
        public String text;
        public long timestamp;
        public boolean read;
    }

    public static class SessionRecord {
        public String token;
        public String username;
        public long expiresAt;
    }

    public static class BlockRecord {
        public String blocker;
        public String blocked;
    }

    public static class ReportRecord {
        public int id;
        public String reporter;
        public String targetType;
        public int targetId;
        public long commentTimestamp;
        public String targetUsername;
        public String reason;
        public String status;
        public long createdAt;
    }

    public static class DeletionRequestRecord {
        public int id;
        public String username;
        public String contact;
        public String details;
        public String status;
        public long createdAt;
    }
}
