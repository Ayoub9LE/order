# Étape 1 : compiler avec Maven et le JDK
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# Étape 2 : l'image finale, avec Java seul (JRE), sans Maven ni code source
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/order.jar .
RUN useradd --uid 10001 --no-create-home app
USER 10001
EXPOSE 8000
# La JVM utilise au maximum 60 % de la mémoire du conteneur pour ses objets
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "order.jar"]
