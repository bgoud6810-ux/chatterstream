# ---- Stage 1: build with the full JDK and run the test suite ----
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app

COPY src ./src
COPY test ./test

RUN find src -name "*.java" > sources.txt \
    && javac -encoding UTF-8 -d out @sources.txt \
    && find test -name "*.java" > test-sources.txt \
    && javac -encoding UTF-8 -cp out -d test-out @test-sources.txt \
    && java -cp "out:test-out" com.chatterstream.ChatterStreamTests

# ---- Stage 2: small JRE runtime ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=build /app/out ./out
COPY assets ./assets
COPY seed-media ./seed-media
RUN mkdir -p /app/data

ENV PORT=8080 \
    CHATTER_DATA_DIR=/app/data \
    CHATTER_ASSETS_DIR=/app/assets \
    CHATTER_SEED_MEDIA_DIR=/app/seed-media \
    CHATTER_NO_BROWSER=true

EXPOSE 8080
VOLUME ["/app/data"]

ENTRYPOINT ["java", "-cp", "out", "com.chatterstream.Main"]
