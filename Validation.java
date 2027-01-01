import java.util.regex.Pattern;

public final class Validation {
    public static final int USERNAME_MIN = 3;
    public static final int USERNAME_MAX = 24;
    public static final int PASSWORD_MIN = 6;
    public static final int PASSWORD_MAX = 128;
    public static final int DISPLAY_NAME_MAX = 40;
    public static final int POST_TEXT_MAX = 2000;
    public static final int COMMENT_MAX = 1000;
    public static final int MESSAGE_MAX = 2000;
    public static final int MEDIA_PATH_MAX = 500;

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_]{" + USERNAME_MIN + "," + USERNAME_MAX + "}$");

    private Validation() {}

    public static String requireUsername(String username) {
        if (username == null) {
            throw new IllegalArgumentException("Username is required");
        }
        String trimmed = username.trim();
        if (!USERNAME.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Username must be 3-24 letters, numbers, or underscores");
        }
        return trimmed;
    }

    public static String requirePassword(String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Password is required");
        }
        if (password.length() < PASSWORD_MIN || password.length() > PASSWORD_MAX) {
            throw new IllegalArgumentException("Password must be 6-128 characters");
        }
        return password;
    }

    public static String optionalDisplayName(String displayName) {
        if (displayName == null) {
            return null;
        }
        String trimmed = displayName.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Display name cannot be empty");
        }
        if (trimmed.length() > DISPLAY_NAME_MAX) {
            throw new IllegalArgumentException("Display name is too long");
        }
        return trimmed;
    }

    public static String optionalMedia(String media) {
        if (media == null) {
            return null;
        }
        String trimmed = media.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MEDIA_PATH_MAX) {
            throw new IllegalArgumentException("Media path is too long");
        }
        return trimmed;
    }

    public static String requirePostContent(String text, String media) {
        String cleanText = text == null ? "" : text.trim();
        if (cleanText.length() > POST_TEXT_MAX) {
            throw new IllegalArgumentException("Post is too long");
        }
        if (cleanText.isEmpty() && (media == null || media.isEmpty())) {
            throw new IllegalArgumentException("Post cannot be empty");
        }
        return cleanText;
    }

    public static String requireComment(String text) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Comment cannot be empty");
        }
        String trimmed = text.trim();
        if (trimmed.length() > COMMENT_MAX) {
            throw new IllegalArgumentException("Comment is too long");
        }
        return trimmed;
    }

    public static String requireMessage(String text) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty");
        }
        String trimmed = text.trim();
        if (trimmed.length() > MESSAGE_MAX) {
            throw new IllegalArgumentException("Message is too long");
        }
        return trimmed;
    }
}
