FROM gradle:8.10.2-jdk17 AS build
WORKDIR /src
COPY . .
RUN gradle installDist --no-daemon

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/build/install/backend/ ./
EXPOSE 8080
CMD ["bin/backend"]
