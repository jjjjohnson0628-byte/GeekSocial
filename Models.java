import java.util.ArrayList;
import java.util.List;

public final class Models {
    private Models() {}

    public static class UserRecord {
        public String username;
        public String displayName;
        public String passwordHash;
        public String profilePhoto;
        public List<String> followers = new ArrayList<>();
        public List<String> following = new ArrayList<>();
    }

    public static class PostRecord {
        public int id;
        public String author;
        public String text;
        public String media;
        public long timestamp;
        public List<String> likes = new ArrayList<>();
        public List<CommentRecord> comments = new ArrayList<>();
    }

    public static class CommentRecord {
        public String author;
        public String text;
        public long timestamp;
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
}
