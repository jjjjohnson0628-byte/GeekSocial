import java.io.File;

public final class DataStores {
    private DataStores() {}

    public static DataStore openFromEnvironment() {
        String databaseUrl = System.getenv("DATABASE_URL");
        DataStore store;
        if (databaseUrl != null && !databaseUrl.isBlank()) {
            store = new PostgresDataStore(databaseUrl);
        } else {
            String dataDir = System.getenv().getOrDefault("DATA_DIR", "data");
            store = new FileDataStore(new File(dataDir));
        }
        store.init();
        return store;
    }
}
