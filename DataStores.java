import java.io.File;

public final class DataStores {
    private DataStores() {}

    public static DataStore openFromEnvironment() {
        String mongoUri = System.getenv("MONGODB_URI");
        DataStore store;
        if (mongoUri != null && !mongoUri.isBlank()) {
            String dbName = System.getenv().getOrDefault("MONGODB_DB", "geeksocial");
            store = new MongoDataStore(mongoUri, dbName);
        } else {
            String dataDir = System.getenv().getOrDefault("DATA_DIR", "data");
            store = new FileDataStore(new File(dataDir));
        }
        store.init();
        return store;
    }
}
