FROM maven:3.9-eclipse-temurin-17 AS backend-build
WORKDIR /build
COPY backend/pom.xml ./pom.xml
COPY backend/src ./src
RUN mvn -B package org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/lib

FROM node:22-bookworm-slim AS frontend-build
WORKDIR /build
COPY frontend/package*.json ./
RUN npm ci --omit=dev

FROM node:22-bookworm-slim
RUN apt-get update \
    && apt-get install -y --no-install-recommends openjdk-17-jre-headless tini procps \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=backend-build /build/target/classes ./backend/classes
COPY --from=backend-build /build/target/lib ./backend/lib
COPY backend/src/main/proto/domino.proto ./backend/src/main/proto/domino.proto
COPY --from=frontend-build /build/node_modules ./frontend/node_modules
COPY frontend/package.json frontend/server.js ./frontend/
COPY frontend/public ./frontend/public
COPY start.sh ./start.sh
RUN sed -i 's/\r$//' /app/start.sh && chmod +x /app/start.sh
ENV PORT=3000
ENV NODE_OPTIONS=--max-old-space-size=64
USER node
EXPOSE 3000
ENTRYPOINT ["/usr/bin/tini", "--"]
CMD ["/bin/bash", "/app/start.sh"]
