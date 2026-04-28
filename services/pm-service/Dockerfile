FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app
COPY services/pm-service/pom.xml .
COPY services/pm-service/src ./src
RUN apk add --no-cache maven && mvn package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
COPY --from=builder /app/target/pm-service-1.0.0.jar /app.jar
EXPOSE 50058
ENTRYPOINT ["java", "-jar", "/app.jar"]
