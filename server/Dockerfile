# Site de vérification Sceau. Construit depuis la racine du dépôt (le serveur réutilise :core, :signing et :stamp) :
#   docker compose build      (voir docker-compose.yml)
# Multi-étapes : l'image finale ne contient qu'un JRE et le jar, sans sources ni outils de build.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY i18n ./i18n
COPY core ./core
COPY signing ./signing
COPY stamp ./stamp
COPY server ./server
# desktopApp est déclaré dans settings.gradle.kts : un script vide suffit, rien n'en est compilé ici.
RUN mkdir -p desktopApp && echo "" > desktopApp/build.gradle.kts
RUN ./gradlew :server:bootJar --no-daemon -q -Dorg.gradle.configuration-cache=false

FROM eclipse-temurin:21-jre
WORKDIR /app
# Utilisateur sans privilège : le service n'a aucune raison de tourner en root.
RUN useradd --system --uid 1001 sceau
COPY --from=build /src/server/build/libs/server.jar app.jar
USER sceau
EXPOSE 8080
# -XX:-UsePerfData : pas de fichier de compteurs JVM dans /tmp (rien d'inutile écrit sur disque).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-XX:+UseSerialGC", "-XX:-UsePerfData", "-jar", "/app/app.jar"]
