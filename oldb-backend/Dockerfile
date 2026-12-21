# Multi-stage production image for OLDB API
FROM maven:3.9.9-eclipse-temurin-17-alpine AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl \
  && addgroup -S oldb && adduser -S oldb -G oldb \
  && mkdir -p /var/oldb/uploads \
  && chown -R oldb:oldb /var/oldb
COPY --from=build /src/target/*.jar /app/app.jar
USER oldb
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod
ENV TZ=Europe/Istanbul
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-jar", "/app/app.jar"]
