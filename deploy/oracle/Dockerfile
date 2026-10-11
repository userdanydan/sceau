# Image de production du serveur : emballe le jar construit et testé sur le Mac (./gradlew ciCheck / :server:bootJar).
# Pas de compilation ici : la production contient exactement le jar qui a passé les tests.
# (server/Dockerfile, multi-étapes, reste celui de la boucle locale docker-compose.yml.)
FROM eclipse-temurin:21-jre
WORKDIR /app
# Utilisateur sans privilège : le service n'a aucune raison de tourner en root.
RUN useradd --system --uid 1001 sceau
COPY server/build/libs/server.jar app.jar
USER sceau
EXPOSE 8080
# -XX:-UsePerfData : pas de fichier de compteurs JVM dans /tmp (rien d'inutile écrit sur disque).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-XX:+UseSerialGC", "-XX:-UsePerfData", "-jar", "/app/app.jar"]
