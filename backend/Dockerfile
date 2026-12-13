FROM gradle:8.10.2-jdk17 AS build
WORKDIR /src
COPY . .
RUN gradle :backend:installDist --no-daemon

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/backend/build/install/backend/ ./
EXPOSE 8080
CMD ["bin/backend"]
