ARG BASE_IMAGE
FROM ${BASE_IMAGE}
COPY datasource.yaml /etc/grafana/provisioning/datasources/datasource.yaml
COPY dashboards.yaml /etc/grafana/provisioning/dashboards/dashboards.yaml
COPY dashboards/ /etc/grafana/dashboards/
# Open the platform overview by default
ENV GF_DASHBOARDS_DEFAULT_HOME_DASHBOARD_PATH=/etc/grafana/dashboards/01-platform-overview.json
COPY alerting/ /etc/grafana/provisioning/alerting/
