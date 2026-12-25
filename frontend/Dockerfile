# syntax=docker/dockerfile:1

# ---------- build ----------
FROM node:22-alpine AS build
WORKDIR /build

COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY tsconfig.json vite.config.ts index.html ./
COPY public ./public
COPY src ./src
RUN npm run build

# ---------- runtime ----------
# alpine:3.21 provides matching ABI between nginx and nginx-mod-http-brotli.
FROM alpine:3.21

RUN apk add --no-cache nginx nginx-mod-http-brotli wget \
    && addgroup -S app && adduser -S -G app app \
    && mkdir -p /usr/share/nginx/html /var/log/nginx /var/lib/nginx/tmp \
    && chown -R app:app /usr/share/nginx/html /var/log/nginx /var/lib/nginx /tmp

COPY nginx.conf /etc/nginx/nginx.conf
COPY --from=build /build/dist /usr/share/nginx/html

USER app
EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]
