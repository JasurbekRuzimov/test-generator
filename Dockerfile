# syntax=docker/dockerfile:1

# ---------- 1-bosqich: build (Maven + Tailwind CSS) ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Avval faqat pom.xml va package*.json: kod o'zgarganda kutubxonalar qayta yuklanmaydi
COPY pom.xml package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -DskipFrontend dependency:go-offline

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -DskipTests package \
 && cp target/test-generator-*.jar /build/app.jar

# ---------- 2-bosqich: ishga tushirish ----------
FROM eclipse-temurin:17-jre-jammy

ENV TZ=Asia/Tashkent \
    LANG=C.UTF-8 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/* \
 && groupadd --system app && useradd --system --gid app --home-dir /app app \
 && mkdir -p /app/storage && chown -R app:app /app

WORKDIR /app
COPY --from=build --chown=app:app /build/app.jar /app/app.jar

USER app
# Yaratilgan PDF'lar shu yerda saqlanadi (docker-compose'da volume ulangan)
VOLUME ["/app/storage"]
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD curl -fsS http://localhost:8080/login > /dev/null || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
