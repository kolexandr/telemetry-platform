FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline
COPY src src
# Tests need Docker (Testcontainers) and run in CI instead.
RUN ./mvnw -q package -DskipTests && cp target/backend-*.jar app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home app
USER app
COPY --from=build /app/app.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
