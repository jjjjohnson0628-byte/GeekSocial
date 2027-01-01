FROM eclipse-temurin:17-jdk

WORKDIR /app

COPY PasswordHasher.java Validation.java Models.java DataStore.java ./
COPY FileDataStore.java PostgresDataStore.java DataStores.java SocialAppServer.java ./
COPY lib/gson-2.10.1.jar lib/postgresql-42.7.7.jar ./lib/

RUN javac -cp "lib/*" PasswordHasher.java Validation.java Models.java DataStore.java \
    FileDataStore.java PostgresDataStore.java DataStores.java SocialAppServer.java

EXPOSE 8080

CMD ["java", "-cp", ".:lib/*", "SocialAppServer"]
