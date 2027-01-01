import java.util.List;
import java.util.Set;

public interface DataStore {
    void init();

    boolean register(String username, String passwordHash);

    Models.UserRecord findUser(String username);

    void updatePasswordHash(String username, String passwordHash);

    void updateUser(String username, String displayName, String profilePhoto);

    List<Models.UserRecord> listUsers();

    void follow(String follower, String followee);

    void unfollow(String follower, String followee);

    Models.PostRecord addPost(String author, String text, String media);

    List<Models.PostRecord> listPosts();

    Models.PostRecord getPostByIndex(int index);

    Models.PostRecord getPostById(int id);

    void likePost(int postId, String username);

    void unlikePost(int postId, String username);

    void addComment(int postId, String author, String text);

    Models.MessageRecord sendMessage(String sender, String recipient, String text);

    List<Models.MessageRecord> getConversation(String user1, String user2);

    Set<String> getContacts(String username);

    int getUnreadCount(String username);

    int getUnreadCountFrom(String recipient, String sender);

    void markConversationRead(String recipient, String sender);

    void saveSession(String token, String username, long expiresAt);

    Models.SessionRecord findSession(String token);

    void deleteSession(String token);

    void deleteSessionsForUser(String username);

    void acceptTerms(String username);

    boolean hasAcceptedTerms(String username);

    void setBanned(String username, boolean banned);

    void blockUser(String blocker, String blocked);

    void unblockUser(String blocker, String blocked);

    boolean isBlocked(String blocker, String blocked);

    boolean isBlockedEitherWay(String user1, String user2);

    List<String> listBlocked(String blocker);

    Models.ReportRecord addReport(Models.ReportRecord report);

    List<Models.ReportRecord> listReports();

    void resolveReport(int reportId, String status);

    void hidePost(int postId);

    void hideComment(int postId, long commentTimestamp);

    void deleteAccount(String username);

    Models.DeletionRequestRecord addDeletionRequest(String username, String contact, String details);

    List<Models.DeletionRequestRecord> listDeletionRequests();

    void resolveDeletionRequest(int requestId, String status);

    String storageName();
}
