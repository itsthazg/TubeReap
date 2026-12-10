# Build tu goc repo: docker build -f webapp/Dockerfile -t tubereap-web .
# Stage 1: build React frontend (animate-ui) -> webapp/frontend/dist
FROM node:22-slim AS frontend
WORKDIR /src/webapp/frontend
COPY webapp/frontend/package.json webapp/frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY webapp/frontend/vite.config.ts webapp/frontend/tsconfig.json webapp/frontend/index.html ./
COPY webapp/frontend/src ./src
COPY webapp/frontend/public ./public
RUN npm run build

# Stage 2: build Rust server voi frontend da nhung (rust-embed)
FROM rust:1.83-slim AS build
WORKDIR /src

# Core tubereap (path dependency) + webapp + tai nguyen dung chung tu docs/
COPY rust/tubereap/Cargo.toml rust/tubereap/Cargo.lock rust/tubereap/
COPY rust/tubereap/src rust/tubereap/src
COPY webapp/Cargo.toml webapp/Cargo.lock webapp/
COPY webapp/src webapp/src
COPY --from=frontend /src/webapp/frontend/dist webapp/frontend/dist
COPY docs/favicon.png docs/favicon.png
COPY docs/assets/brand-mark.png docs/assets/brand-mark.png
COPY docs/assets/fonts docs/assets/fonts

RUN cargo build --release --locked --manifest-path webapp/Cargo.toml

FROM debian:bookworm-slim
# yt-dlp (standalone zipapp) + ffmpeg: YouTube extraction and A/V merging.
# Without them the server still serves direct-media links via the Rust core.
RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 ffmpeg ca-certificates curl \
    && curl -fsSL -o /usr/local/bin/yt-dlp https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp \
    && chmod +x /usr/local/bin/yt-dlp \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --create-home --shell /usr/sbin/nologin app
COPY --from=build /src/webapp/target/release/tubereap-web /usr/local/bin/tubereap-web
USER app
ENV PORT=8090
EXPOSE 8090
CMD ["tubereap-web"]
