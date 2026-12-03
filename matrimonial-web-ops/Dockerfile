# syntax=docker/dockerfile:1.7

# FROM node:22-alpine AS builder
# WORKDIR /app

# # Install dependencies first for better layer caching.
# COPY package*.json ./
# # RUN npm ci --legacy-peer-deps --no-audit --no-fund

# # Build Angular production assets.
# COPY . .
# RUN npx build --configuration production

# FROM nginx:1.27-alpine AS runtime

# # Use project Nginx config tuned for SPA routing and static asset caching.
# COPY nginx/default.conf /etc/nginx/conf.d/default.conf
# COPY --from=builder /app/dist/gateway-frontend/browser /usr/share/nginx/html

# EXPOSE 80
# HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
#   CMD wget -q -O /dev/null http://127.0.0.1/ || exit 1

# CMD ["nginx", "-g", "daemon off;"]

# Build stage
FROM node:22-alpine AS build

WORKDIR /app

# rou-shared-lib is a file: dependency on the packed .tgz (Rider-angular-common/build.sh), so it must be in the image first.
COPY package*.json rou-shared-lib-*.tgz ./
RUN ls rou-shared-lib-*.tgz >/dev/null 2>&1 || (echo "ERROR: rou-shared-lib-0.0.1.tgz is missing from the build context. Run Rider-angular-common/build.sh (it copies the packed library into every app) before docker build, and build without a cached COPY layer." >&2; exit 1)
RUN npm install --no-audit --no-fund

COPY . .

# production = https://ops.pasupukumkuma.net; dev = the dev server (https://ops-dev.pasupukumkuma.net).
ARG APP_PROFILE=production
RUN npm run build -- --configuration ${APP_PROFILE}

# Serve stage
FROM nginx:1.27-alpine

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/matrimonial-web-ops/browser /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
