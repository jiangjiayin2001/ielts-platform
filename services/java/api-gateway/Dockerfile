FROM eclipse-temurin:21.0.4_7-jdk-jammy@sha256:0472478e22da0f66043fa6acd8cd30126592349f47937adafc2340794e5bf06a AS build

WORKDIR /workspace

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl wget \
    && rm -rf /var/lib/apt/lists/*

COPY . .

RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -pl api-gateway -am -DskipTests package

FROM eclipse-temurin:21.0.4_7-jre-jammy@sha256:ce644c2da74d34ca9b9ddd6d3aa72d0f80a4d8f90454270985af8fc986c60dfc AS runtime

RUN groupadd --gid 10001 app \
    && useradd --uid 10001 --gid app --create-home app

WORKDIR /app

COPY --from=build --chown=app:app /workspace/api-gateway/target/api-gateway-0.1.0-SNAPSHOT.jar /app/app.jar

ARG VERSION=m0-8
LABEL org.opencontainers.image.version=$VERSION
USER app
EXPOSE 8080

ENV BUSINESS_API_URL=http://business-api:8081

ENTRYPOINT ["java", "-jar", "/app/app.jar"]