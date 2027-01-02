public final class PolicyVersions {
    public static final String CURRENT = "2027-01-02";

    private PolicyVersions() {}

    public static boolean isCurrent(Models.UserRecord user) {
        return user != null
            && user.termsAcceptedAt > 0
            && user.privacyAcceptedAt > 0
            && CURRENT.equals(user.acceptedPolicyVersion);
    }
}
