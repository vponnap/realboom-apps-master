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

COPY package*.json ./
RUN npm install --no-audit --no-fund

COPY . .

# Origin of the site the food backend is reached through. When given, it replaces the one in src/app/core/environment.ts (the file keeps
# a default for local runs). The API path (/api/v1/food) is in that file, not here. Set by the FoodAdminWeb Jenkins job.
ARG API_ORIGIN=
RUN if [ -n "$API_ORIGIN" ]; then sed -i "s#const apiOrigin = \"[^\"]*\"#const apiOrigin = \"${API_ORIGIN}\"#" src/app/core/environment.ts; fi

ARG APP_PROFILE=production
RUN npm run build -- --configuration ${APP_PROFILE}

# Serve stage
FROM nginx:1.27-alpine

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/admin-web/browser /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
