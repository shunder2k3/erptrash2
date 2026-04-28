FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app
COPY services/crm-service/pom.xml .
COPY services/crm-service/src ./src
RUN apk add --no-cache maven && mvn package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
COPY --from=builder /app/target/crm-service-1.0.0.jar /app.jar
EXPOSE 50055
ENTRYPOINT ["java", "-jar", "/app.jar"]
