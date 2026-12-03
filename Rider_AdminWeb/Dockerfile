FROM node:20 AS build

WORKDIR /app

# rou-shared-lib is a file: dependency on the packed .tgz (see Rider-angular-common), so it has
# to be in the image before npm install.
COPY package*.json rou-shared-lib-*.tgz ./
RUN ls rou-shared-lib-*.tgz >/dev/null 2>&1 || (echo "ERROR: rou-shared-lib-0.0.1.tgz is missing from the build context. Run Rider-angular-common/build.sh (it copies the packed library into every app) before docker build, and build without a cached COPY layer." >&2; exit 1)

RUN npm install --legacy-peer-deps

COPY . .

# Angular build configuration (realboom | dev | development | adityarailcab | production); defaults to realboom.
ARG PROFILE=realboom
# Browser key of Google Maps (Maps JavaScript API). When given, it is written into the profile's environment file; the file
# itself keeps it empty, so builds without a key use OpenStreetMap. The key is public in the built site by design.
ARG GOOGLE_MAPS_API_KEY=
RUN F=src/environments/environment.${PROFILE}.ts; [ -f "$F" ] || F=src/environments/environment.ts; \
    if [ -n "$GOOGLE_MAPS_API_KEY" ]; then sed -i "s#googleMapsApiKey: ''#googleMapsApiKey: '${GOOGLE_MAPS_API_KEY}'#" "$F"; fi
RUN npm run build -- --configuration ${PROFILE}


FROM nginx:alpine

COPY --from=build /app/dist/realboom-admin/browser /usr/share/nginx/html

COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]