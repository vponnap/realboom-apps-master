# Angular 21 needs Node >= 20.19, so the build stage uses Node 22 LTS.
FROM node:22 AS build

WORKDIR /app

# rou-shared-lib is a file: dependency on the packed .tgz (see Rider-angular-common/build.sh), so it has
# to be in the image before npm install.
COPY package*.json rou-shared-lib-*.tgz ./
RUN ls rou-shared-lib-*.tgz >/dev/null 2>&1 || (echo "ERROR: rou-shared-lib-0.0.1.tgz is missing from the build context. Run Rider-angular-common/build.sh (it copies the packed library into every app) before docker build, and build without a cached COPY layer." >&2; exit 1)

RUN npm install --legacy-peer-deps

COPY . .

# Angular build configuration (realboom | dev | development | adityarailcab | production); defaults to realboom.
# dev = the dev server (https://dev.pasupukumkuma.net); realboom = QA/UAT/production (https://pasupukumkuma.net).
ARG PROFILE=realboom
RUN npx ng build --configuration ${PROFILE}


FROM nginx:alpine

COPY --from=build /app/dist/matrimonial-web-customer/browser /usr/share/nginx/html

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/security-headers.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
