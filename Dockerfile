FROM eclipse-temurin:17-jdk

WORKDIR /app

COPY PasswordHasher.java Validation.java PolicyVersions.java Models.java DataStore.java ./
COPY FileDataStore.java MongoDataStore.java DataStores.java SocialAppServer.java ./
COPY lib/gson-2.10.1.jar lib/bson-5.17.0.jar lib/mongodb-driver-core-5.17.0.jar lib/mongodb-driver-sync-5.17.0.jar ./lib/
COPY lib/slf4j-api-2.0.5.jar lib/slf4j-nop-2.0.5.jar ./lib/
COPY web/ ./web/

RUN javac -cp "lib/*" PasswordHasher.java Validation.java PolicyVersions.java Models.java DataStore.java \
    FileDataStore.java MongoDataStore.java DataStores.java SocialAppServer.java

EXPOSE 8080

CMD ["java", "-cp", ".:lib/*", "SocialAppServer"]
