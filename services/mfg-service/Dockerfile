FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app
COPY services/mfg-service/pom.xml .
COPY services/mfg-service/src ./src
RUN apk add --no-cache maven && mvn package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
COPY --from=builder /app/target/mfg-service-1.0.0.jar /app.jar
EXPOSE 50057
ENTRYPOINT ["java", "-jar", "/app.jar"]
