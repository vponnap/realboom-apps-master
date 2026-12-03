"""Generates the realboom Grafana dashboards (JSON) for the Observability pipeline.

Metric names follow the standard Prometheus/Micrometer conventions that the OpenTelemetry Collector's Prometheus
exporter produces (jvm_memory_used_bytes, http_server_requests_seconds_*, ...), and the usual exporter names for
node, cAdvisor, PostgreSQL, Kafka, Redis and Elasticsearch.
"""
import json
import os
import sys

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)

DS = {"type": "prometheus", "uid": "prometheus"}
LOKI = {"type": "loki", "uid": "loki"}
RATE = "$__rate_interval"
SVC = 'service_name=~"$service"'


def tgt(expr, legend="", ref="A", instant=False, table=False, ds=None):
    t = {"datasource": ds or DS, "expr": expr, "legendFormat": legend, "refId": ref}
    if ds is LOKI:
        t["queryType"] = "instant" if instant else "range"
    if instant:
        t["instant"] = True
        t["range"] = False
    if table:
        t["format"] = "table"
    return t


def thresholds(steps):
    return {"mode": "absolute", "steps": [{"color": c, "value": v} for c, v in steps]}


class Dash:
    def __init__(self, uid, title, tags, variables=None, description=""):
        self.uid, self.title, self.tags = uid, title, tags
        self.vars = variables or []
        self.description = description
        self.panels = []
        self._id = 1
        self._x = 0
        self._y = 0
        self._rowh = 0

    def _place(self, w, h):
        if self._x + w > 24:
            self._x = 0
            self._y += self._rowh
            self._rowh = 0
        x, y = self._x, self._y
        self._x += w
        self._rowh = max(self._rowh, h)
        return x, y

    def newline(self):
        if self._x:
            self._x = 0
            self._y += self._rowh
            self._rowh = 0

    def row(self, title):
        self.newline()
        self.panels.append({"id": self._id, "type": "row", "title": title, "collapsed": False,
                            "gridPos": {"h": 1, "w": 24, "x": 0, "y": self._y}, "panels": []})
        self._id += 1
        self._y += 1

    def add(self, title, kind, targets, w=12, h=8, unit="short", desc="", mn=None, mx=None, steps=None,
            stack=False, decimals=None, mappings=None, legend_bottom=True, transformations=None, overrides=None,
            color_mode="value", ds=None):
        x, y = self._place(w, h)
        defaults = {"unit": unit, "color": {"mode": "palette-classic"}}
        if mn is not None:
            defaults["min"] = mn
        if mx is not None:
            defaults["max"] = mx
        if decimals is not None:
            defaults["decimals"] = decimals
        if mappings:
            defaults["mappings"] = mappings
        if steps:
            defaults["thresholds"] = thresholds(steps)
            if kind in ("stat", "gauge", "bargauge"):
                defaults["color"] = {"mode": "thresholds"}
        elif kind in ("stat", "gauge", "bargauge"):
            defaults["color"] = {"mode": "fixed", "fixedColor": "blue"}
        p = {"id": self._id, "type": kind, "title": title, "description": desc, "datasource": ds or DS,
             "gridPos": {"h": h, "w": w, "x": x, "y": y}, "targets": targets,
             "fieldConfig": {"defaults": defaults, "overrides": overrides or []}, "options": {}}
        if kind == "timeseries":
            defaults["custom"] = {"lineWidth": 1, "fillOpacity": 12, "showPoints": "never", "spanNulls": False,
                                  "stacking": {"mode": "normal" if stack else "none", "group": "A"}}
            p["options"] = {"legend": {"displayMode": "table" if legend_bottom else "list", "placement": "bottom",
                                       "calcs": ["lastNotNull", "max"] if legend_bottom else []},
                            "tooltip": {"mode": "multi", "sort": "desc"}}
        elif kind == "stat":
            p["options"] = {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                            "colorMode": color_mode, "graphMode": "area", "textMode": "auto"}
        elif kind == "gauge":
            p["options"] = {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                            "showThresholdLabels": False, "showThresholdMarkers": True}
        elif kind == "bargauge":
            p["options"] = {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                            "displayMode": "gradient", "orientation": "horizontal"}
        elif kind == "table":
            p["options"] = {"showHeader": True, "cellHeight": "sm"}
        elif kind == "logs":
            p["options"] = {"showTime": True, "showLabels": False, "showCommonLabels": False, "wrapLogMessage": True,
                            "prettifyLogMessage": False, "enableLogDetails": True, "dedupStrategy": "none",
                            "sortOrder": "Descending"}
        if transformations:
            p["transformations"] = transformations
        self.panels.append(p)
        self._id += 1

    def render(self):
        return {
            "uid": self.uid, "title": self.title, "tags": ["realboom"] + self.tags, "description": self.description,
            "timezone": "browser", "schemaVersion": 39, "version": 1, "editable": True, "graphTooltip": 1,
            "refresh": "30s", "time": {"from": "now-6h", "to": "now"},
            "templating": {"list": self.vars},
            # Deployment markers: a vertical line whenever a realboom container (re)starts, i.e. after every Jenkins deploy,
            # so a change in latency or errors can be matched to "uam redeployed at 22:51".
            "annotations": {"list": [{
                "name": "Deploys / restarts", "enable": True, "iconColor": "blue", "datasource": DS,
                "expr": 'sum by (name)(changes(container_start_time_seconds{name=~"realboom-.*"}[2m])) > 0',
                "step": "60s", "titleFormat": "{{name}}", "textFormat": "container (re)started", "tagKeys": "name"}]},
            "links": [{"type": "dashboards", "title": "Realboom dashboards", "tags": ["realboom"],
                       "asDropdown": True, "includeVars": False, "keepTime": True}],
            "panels": self.panels,
        }

    def write(self, name):
        with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
            json.dump(self.render(), f, indent=2)
            f.write("\n")


def var_query(name, query, label=None, multi=True, include_all=True):
    return {"name": name, "label": label or name, "type": "query", "datasource": DS,
            "query": {"query": query, "refId": name}, "definition": query, "refresh": 2, "sort": 1,
            "multi": multi, "includeAll": include_all, "allValue": ".*", "current": {"selected": True, "text": "All", "value": "$__all"}}


SERVICE_VAR = var_query("service", "label_values(process_uptime_seconds, service_name)", "Service")

RED_AT = lambda warn, crit: [("green", None), ("orange", warn), ("red", crit)]

# =====================================================================================================
# 1. Platform overview
# =====================================================================================================
d = Dash("realboom-overview", "Realboom / Platform Overview", ["overview"],
         description="Health of the whole platform at a glance: services, containers, databases, host, active alerts.")
d.row("Health at a glance")
d.add("Java services reporting", "stat", [tgt('count(count by (service_name)(process_uptime_seconds))')], w=4, h=4,
      steps=[("red", None), ("green", 1)], desc="Services that pushed metrics in the last 5 minutes.")
d.add("Containers running", "stat", [tgt('count(container_memory_working_set_bytes{name=~"realboom-.*"})')], w=4, h=4,
      steps=[("red", None), ("green", 1)])
d.add("Container restarts (1h)", "stat", [tgt('sum(changes(container_start_time_seconds{name=~"realboom-.*"}[1h])) or vector(0)')],
      w=4, h=4, steps=[("green", None), ("orange", 1), ("red", 5)], desc="Restarts or redeploys in the last hour.")
d.add("Requests / s", "stat", [tgt('sum(rate(http_server_requests_seconds_count[' + RATE + ']))')], w=4, h=4, unit="reqps")
d.add("5xx error rate", "stat",
      [tgt('100 * sum(rate(http_server_requests_seconds_count{status=~"5.."}[' + RATE + '])) / clamp_min(sum(rate(http_server_requests_seconds_count[' + RATE + '])), 1)')],
      w=4, h=4, unit="percent", steps=RED_AT(1, 5), decimals=2)
d.add("Firing alerts", "stat", [tgt('count(ALERTS{alertstate="firing"}) or vector(0)')], w=4, h=4,
      steps=[("green", None), ("red", 1)])

d.row("Host (EC2 instance)")
d.add("CPU used", "gauge", [tgt('100 - avg(rate(node_cpu_seconds_total{mode="idle"}[' + RATE + '])) * 100')], w=6, h=5,
      unit="percent", mn=0, mx=100, steps=RED_AT(70, 90))
d.add("Memory used", "gauge", [tgt('100 * (1 - node_memory_MemAvailable_bytes / node_memory_MemTotal_bytes)')], w=6, h=5,
      unit="percent", mn=0, mx=100, steps=RED_AT(80, 92))
d.add("Disk used (/)", "gauge",
      [tgt('100 - 100 * node_filesystem_avail_bytes{mountpoint="/",fstype!~"tmpfs|overlay"} / node_filesystem_size_bytes{mountpoint="/",fstype!~"tmpfs|overlay"}')],
      w=6, h=5, unit="percent", mn=0, mx=100, steps=RED_AT(75, 88), desc="The root volume. Above ~85% builds and image pulls start failing.")
d.add("Load average (1m)", "stat", [tgt('node_load1')], w=6, h=5, decimals=2, steps=RED_AT(4, 8))

d.row("Data stores")
d.add("PostgreSQL", "stat", [tgt('min(pg_up)')], w=4, h=4, mappings=[{"type": "value", "options": {"0": {"text": "DOWN", "color": "red"}, "1": {"text": "UP", "color": "green"}}}],
      steps=[("red", None), ("green", 1)])
d.add("Redis instances up", "stat", [tgt('sum(redis_up)')], w=4, h=4, steps=[("red", None), ("green", 1)])
d.add("Kafka brokers", "stat", [tgt('max(kafka_brokers)')], w=4, h=4, steps=[("red", None), ("green", 1)])
d.add("Elasticsearch", "stat",
      [tgt('max(elasticsearch_cluster_health_status{color="green"}) * 2 + max(elasticsearch_cluster_health_status{color="yellow"})')],
      w=4, h=4, mappings=[{"type": "value", "options": {"2": {"text": "GREEN", "color": "green"}, "1": {"text": "YELLOW", "color": "orange"}, "0": {"text": "RED", "color": "red"}}}],
      steps=[("red", None), ("orange", 1), ("green", 2)])
d.add("DB connections used", "gauge", [tgt('100 * sum(pg_stat_database_numbackends) / max(pg_settings_max_connections)')], w=4, h=4,
      unit="percent", mn=0, mx=100, steps=RED_AT(70, 90))
d.add("Kafka consumer lag", "stat", [tgt('sum(kafka_consumergroup_lag) or vector(0)')], w=4, h=4, steps=RED_AT(1000, 10000))

d.row("Services")
d.add("Service status", "table",
      [tgt('max by (service_name)(process_uptime_seconds)', ref="A", instant=True, table=True),
       tgt('100 * sum by (service_name)(jvm_memory_used_bytes{area="heap"}) / sum by (service_name)(jvm_memory_max_bytes{area="heap"})', ref="B", instant=True, table=True),
       tgt('100 * max by (service_name)(process_cpu_usage)', ref="C", instant=True, table=True),
       tgt('sum by (service_name)(rate(http_server_requests_seconds_count[5m]))', ref="D", instant=True, table=True),
       tgt('100 * sum by (service_name)(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / clamp_min(sum by (service_name)(rate(http_server_requests_seconds_count[5m])), 0.0001)', ref="E", instant=True, table=True)],
      w=24, h=11,
      transformations=[
          {"id": "joinByField", "options": {"byField": "service_name", "mode": "outer"}},
          {"id": "organize", "options": {
              "excludeByName": {"Time 1": True, "Time 2": True, "Time 3": True, "Time 4": True, "Time 5": True},
              "renameByName": {"service_name": "Service", "Value #A": "Uptime (s)", "Value #B": "Heap %", "Value #C": "CPU %",
                               "Value #D": "Req/s", "Value #E": "5xx %"}}}],
      overrides=[
          {"matcher": {"id": "byName", "options": "Uptime (s)"}, "properties": [{"id": "unit", "value": "s"}]},
          {"matcher": {"id": "byName", "options": "Heap %"}, "properties": [{"id": "unit", "value": "percent"}, {"id": "decimals", "value": 1},
           {"id": "custom.cellOptions", "value": {"type": "color-text"}}, {"id": "thresholds", "value": thresholds(RED_AT(75, 90))}]},
          {"matcher": {"id": "byName", "options": "CPU %"}, "properties": [{"id": "unit", "value": "percent"}, {"id": "decimals", "value": 1}]},
          {"matcher": {"id": "byName", "options": "Req/s"}, "properties": [{"id": "unit", "value": "reqps"}, {"id": "decimals", "value": 2}]},
          {"matcher": {"id": "byName", "options": "5xx %"}, "properties": [{"id": "unit", "value": "percent"}, {"id": "decimals", "value": 2},
           {"id": "custom.cellOptions", "value": {"type": "color-text"}}, {"id": "thresholds", "value": thresholds(RED_AT(1, 5))}]},
      ])

d.row("Containers")
d.add("CPU by container", "timeseries",
      [tgt('sum by (name)(rate(container_cpu_usage_seconds_total{name=~"realboom-.*"}[' + RATE + '])) * 100', "{{name}}")],
      w=12, h=9, unit="percent", desc="100% = one full CPU core.")
d.add("Memory by container", "timeseries",
      [tgt('container_memory_working_set_bytes{name=~"realboom-.*"}', "{{name}}")], w=12, h=9, unit="bytes")
d.write("01-platform-overview.json")

# =====================================================================================================
# 2. JVM & services
# =====================================================================================================
d = Dash("realboom-jvm", "Realboom / JVM & Services", ["jvm", "services"], [SERVICE_VAR],
         description="Memory, garbage collection, threads, CPU, connection pools and log volume for each Java service.")
d.row("Memory")
d.add("Heap used", "timeseries", [tgt('sum by (service_name)(jvm_memory_used_bytes{area="heap",' + SVC + '})', "{{service_name}}")], w=8, unit="bytes")
d.add("Heap used % of max", "timeseries",
      [tgt('100 * sum by (service_name)(jvm_memory_used_bytes{area="heap",' + SVC + '}) / sum by (service_name)(jvm_memory_max_bytes{area="heap",' + SVC + '})', "{{service_name}}")],
      w=8, unit="percent", mn=0, mx=100, desc="Sustained above ~85% means the heap is too small or there is a leak.")
d.add("Non-heap used (metaspace, code cache)", "timeseries",
      [tgt('sum by (service_name)(jvm_memory_used_bytes{area="nonheap",' + SVC + '})', "{{service_name}}")], w=8, unit="bytes")
d.add("Garbage collection time", "timeseries",
      [tgt('sum by (service_name)(rate(jvm_gc_pause_seconds_sum{' + SVC + '}[' + RATE + ']))', "{{service_name}}")],
      w=8, unit="s", desc="Seconds spent paused for GC, per second. Above 0.05 (5%) is a concern.")
d.add("GC pauses / s", "timeseries",
      [tgt('sum by (service_name)(rate(jvm_gc_pause_seconds_count{' + SVC + '}[' + RATE + ']))', "{{service_name}}")], w=8, unit="ops")
d.add("Classes loaded", "timeseries", [tgt('jvm_classes_loaded_classes{' + SVC + '}', "{{service_name}}")], w=8)
d.row("Threads, CPU and process")
d.add("Live threads", "timeseries", [tgt('jvm_threads_live_threads{' + SVC + '}', "{{service_name}}")], w=8)
d.add("Process CPU", "timeseries", [tgt('100 * process_cpu_usage{' + SVC + '}', "{{service_name}}")], w=8, unit="percent", mn=0)
d.add("System load (1m)", "timeseries", [tgt('system_load_average_1m{' + SVC + '}', "{{service_name}}")], w=8)
d.add("Uptime", "bargauge", [tgt('max by (service_name)(process_uptime_seconds{' + SVC + '})', "{{service_name}}", instant=True)],
      w=12, h=8, unit="s")
d.add("Open file descriptors", "timeseries", [tgt('process_files_open_files{' + SVC + '}', "{{service_name}}")], w=12)
d.row("Database connection pools (HikariCP)")
d.add("Active connections", "timeseries", [tgt('hikaricp_connections_active{' + SVC + '}', "{{service_name}} {{pool}}")], w=6)
d.add("Idle connections", "timeseries", [tgt('hikaricp_connections_idle{' + SVC + '}', "{{service_name}} {{pool}}")], w=6)
d.add("Threads waiting for a connection", "timeseries", [tgt('hikaricp_connections_pending{' + SVC + '}', "{{service_name}} {{pool}}")], w=6,
      desc="Any sustained value above 0 means the pool is exhausted.")
d.add("Connection timeouts / s", "timeseries",
      [tgt('sum by (service_name, pool)(rate(hikaricp_connections_timeout_total{' + SVC + '}[' + RATE + ']))', "{{service_name}} {{pool}}")], w=6, unit="ops")
d.row("Logs")
d.add("Errors logged / s", "timeseries",
      [tgt('sum by (service_name)(rate(logback_events_total{level="error",' + SVC + '}[' + RATE + ']))', "{{service_name}}")], w=12, unit="ops")
d.add("Warnings logged / s", "timeseries",
      [tgt('sum by (service_name)(rate(logback_events_total{level="warn",' + SVC + '}[' + RATE + ']))', "{{service_name}}")], w=12, unit="ops")
d.write("02-jvm-services.json")

# =====================================================================================================
# 3. HTTP / API
# =====================================================================================================
URI_VAR = var_query("uri", 'label_values(http_server_requests_seconds_count{service_name=~"$service"}, uri)', "Endpoint")
d = Dash("realboom-http", "Realboom / HTTP & API", ["http", "api"], [SERVICE_VAR, URI_VAR],
         description="Traffic, errors and latency of every Java service. Percentiles need the latency histogram enabled on the service.")
REQ = 'http_server_requests_seconds_count{' + SVC + ',uri=~"$uri"}'
d.row("Traffic and errors")
d.add("Requests / s by service", "timeseries", [tgt('sum by (service_name)(rate(' + REQ + '[' + RATE + ']))', "{{service_name}}")], w=12, unit="reqps")
d.add("Requests / s by status class", "timeseries",
      [tgt('sum by (status)(rate(' + REQ + '[' + RATE + ']))', "{{status}}")], w=12, unit="reqps", stack=True)
d.add("5xx error rate by service", "timeseries",
      [tgt('100 * sum by (service_name)(rate(http_server_requests_seconds_count{status=~"5..",' + SVC + ',uri=~"$uri"}[' + RATE + '])) / clamp_min(sum by (service_name)(rate(' + REQ + '[' + RATE + '])), 0.0001)', "{{service_name}}")],
      w=12, unit="percent", mn=0)
d.add("4xx rate by service", "timeseries",
      [tgt('sum by (service_name)(rate(http_server_requests_seconds_count{status=~"4..",' + SVC + ',uri=~"$uri"}[' + RATE + ']))', "{{service_name}}")], w=12, unit="reqps")
d.row("Latency")
for q, name in ((0.5, "p50"), (0.95, "p95"), (0.99, "p99")):
    d.add("Latency " + name + " by service", "timeseries",
          [tgt('histogram_quantile(' + str(q) + ', sum by (le, service_name)(rate(http_server_requests_seconds_bucket{' + SVC + ',uri=~"$uri"}[' + RATE + '])))', "{{service_name}}")],
          w=8, unit="s", desc="Needs the http.server.requests histogram; empty until the services are redeployed with it enabled.")
d.add("Average latency by service", "timeseries",
      [tgt('sum by (service_name)(rate(http_server_requests_seconds_sum{' + SVC + ',uri=~"$uri"}[' + RATE + '])) / clamp_min(sum by (service_name)(rate(' + REQ + '[' + RATE + '])), 0.0001)', "{{service_name}}")],
      w=24, unit="s", desc="Always available (sum / count), unlike the percentiles.")
d.row("Endpoints")
d.add("Busiest endpoints (req/s)", "bargauge",
      [tgt('topk(10, sum by (service_name, method, uri)(rate(' + REQ + '[5m])))', "{{service_name}} {{method}} {{uri}}", instant=True)],
      w=12, h=9, unit="reqps")
d.add("Slowest endpoints (avg latency)", "bargauge",
      [tgt('topk(10, sum by (service_name, method, uri)(rate(http_server_requests_seconds_sum{' + SVC + ',uri=~"$uri"}[5m])) / clamp_min(sum by (service_name, method, uri)(rate(' + REQ + '[5m])), 0.0001))', "{{service_name}} {{method}} {{uri}}", instant=True)],
      w=12, h=9, unit="s")
d.add("Endpoints returning 5xx", "table",
      [tgt('sum by (service_name, method, uri, status)(increase(http_server_requests_seconds_count{status=~"5..",' + SVC + ',uri=~"$uri"}[1h])) > 0', instant=True, table=True)],
      w=24, h=9,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": {"Value": "Errors (1h)", "service_name": "Service", "uri": "Endpoint", "method": "Method", "status": "Status"}}}])
d.write("03-http-api.json")

# =====================================================================================================
# 4. PostgreSQL
# =====================================================================================================
DB_VAR = var_query("datname", 'label_values(pg_database_size_bytes, datname)', "Database")
d = Dash("realboom-postgres", "Realboom / PostgreSQL", ["database", "postgres"], [DB_VAR],
         description="The shared Postgres: availability, connections, throughput, cache efficiency, locks and database sizes.")
DBS = 'datname=~"$datname"'
d.row("Overview")
d.add("Status", "stat", [tgt('min(pg_up)')], w=4, h=4, mappings=[{"type": "value", "options": {"0": {"text": "DOWN", "color": "red"}, "1": {"text": "UP", "color": "green"}}}], steps=[("red", None), ("green", 1)])
d.add("Uptime", "stat", [tgt('time() - pg_postmaster_start_time_seconds')], w=4, h=4, unit="s")
d.add("Connections used", "gauge", [tgt('100 * sum(pg_stat_database_numbackends) / max(pg_settings_max_connections)')], w=4, h=4, unit="percent", mn=0, mx=100, steps=RED_AT(70, 90))
d.add("Cache hit ratio", "gauge",
      [tgt('100 * sum(rate(pg_stat_database_blks_hit{' + DBS + '}[' + RATE + '])) / clamp_min(sum(rate(pg_stat_database_blks_hit{' + DBS + '}[' + RATE + '])) + sum(rate(pg_stat_database_blks_read{' + DBS + '}[' + RATE + '])), 1)')],
      w=4, h=4, unit="percent", mn=0, mx=100, steps=[("red", None), ("orange", 90), ("green", 99)], desc="Should stay above 99% for OLTP workloads.")
d.add("Total DB size", "stat", [tgt('sum(pg_database_size_bytes{' + DBS + '})')], w=4, h=4, unit="bytes")
d.add("Deadlocks (1h)", "stat", [tgt('sum(increase(pg_stat_database_deadlocks{' + DBS + '}[1h]))')], w=4, h=4, steps=[("green", None), ("orange", 1), ("red", 5)])
d.row("Connections and throughput")
d.add("Connections per database", "timeseries", [tgt('pg_stat_database_numbackends{' + DBS + '}', "{{datname}}")], w=12)
d.add("Max connections vs used", "timeseries",
      [tgt('sum(pg_stat_database_numbackends)', "used"), tgt('max(pg_settings_max_connections)', "max", ref="B")], w=12)
d.add("Transactions / s", "timeseries",
      [tgt('sum by (datname)(rate(pg_stat_database_xact_commit{' + DBS + '}[' + RATE + ']))', "{{datname}} commit"),
       tgt('sum by (datname)(rate(pg_stat_database_xact_rollback{' + DBS + '}[' + RATE + ']))', "{{datname}} rollback", ref="B")], w=12, unit="ops")
d.add("Rows read / written per second", "timeseries",
      [tgt('sum(rate(pg_stat_database_tup_returned{' + DBS + '}[' + RATE + ']))', "returned", ref="A"),
       tgt('sum(rate(pg_stat_database_tup_fetched{' + DBS + '}[' + RATE + ']))', "fetched", ref="B"),
       tgt('sum(rate(pg_stat_database_tup_inserted{' + DBS + '}[' + RATE + ']))', "inserted", ref="C"),
       tgt('sum(rate(pg_stat_database_tup_updated{' + DBS + '}[' + RATE + ']))', "updated", ref="D"),
       tgt('sum(rate(pg_stat_database_tup_deleted{' + DBS + '}[' + RATE + ']))', "deleted", ref="E")], w=12, unit="ops")
d.row("Storage and locks")
d.add("Database size", "timeseries", [tgt('pg_database_size_bytes{' + DBS + '}', "{{datname}}")], w=12, unit="bytes")
d.add("Temp files (bytes written / s)", "timeseries", [tgt('sum by (datname)(rate(pg_stat_database_temp_bytes{' + DBS + '}[' + RATE + ']))', "{{datname}}")], w=12, unit="Bps",
      desc="Queries spilling to disk: sort or hash memory too small.")
d.add("Locks by mode", "timeseries", [tgt('sum by (mode)(pg_locks_count)', "{{mode}}")], w=12)
d.add("Cache hit ratio per database", "timeseries",
      [tgt('100 * rate(pg_stat_database_blks_hit{' + DBS + '}[' + RATE + ']) / clamp_min(rate(pg_stat_database_blks_hit{' + DBS + '}[' + RATE + ']) + rate(pg_stat_database_blks_read{' + DBS + '}[' + RATE + ']), 1)', "{{datname}}")],
      w=12, unit="percent", mn=0, mx=100)
d.write("04-postgresql.json")

# =====================================================================================================
# 5. Kafka
# =====================================================================================================
d = Dash("realboom-prod-kafka", "Realboom / Kafka", ["messaging", "kafka"],
         description="Broker availability, topic throughput and, most importantly, consumer lag per group and topic.")
d.row("Overview")
d.add("Brokers", "stat", [tgt('max(kafka_brokers)')], w=4, h=4, steps=[("red", None), ("green", 1)])
d.add("Topics", "stat", [tgt('count(count by (topic)(kafka_topic_partitions))')], w=4, h=4)
d.add("Partitions", "stat", [tgt('sum(kafka_topic_partitions)')], w=4, h=4)
d.add("Under-replicated partitions", "stat", [tgt('sum(kafka_topic_partition_under_replicated_partition) or vector(0)')], w=4, h=4, steps=[("green", None), ("red", 1)])
d.add("Total consumer lag", "stat", [tgt('sum(kafka_consumergroup_lag) or vector(0)')], w=4, h=4, steps=RED_AT(1000, 10000))
d.add("Consumer groups", "stat", [tgt('count(count by (consumergroup)(kafka_consumergroup_current_offset))')], w=4, h=4)
d.row("Consumer lag")
d.add("Lag by consumer group and topic", "timeseries",
      [tgt('sum by (consumergroup, topic)(kafka_consumergroup_lag)', "{{consumergroup}} / {{topic}}")], w=24, h=9,
      desc="Messages produced but not yet consumed. A line that only goes up means a consumer is stuck or too slow.")
d.row("Throughput")
d.add("Messages produced / s by topic", "timeseries",
      [tgt('sum by (topic)(rate(kafka_topic_partition_current_offset[' + RATE + ']))', "{{topic}}")], w=12, unit="ops")
d.add("Messages consumed / s by group", "timeseries",
      [tgt('sum by (consumergroup, topic)(rate(kafka_consumergroup_current_offset[' + RATE + ']))', "{{consumergroup}} / {{topic}}")], w=12, unit="ops")
d.add("Partitions per topic", "table", [tgt('max by (topic)(kafka_topic_partitions)', instant=True, table=True)], w=12, h=8,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": {"Value": "Partitions", "topic": "Topic"}}}])
d.add("Messages stored per topic", "table", [tgt('sum by (topic)(kafka_topic_partition_current_offset - kafka_topic_partition_oldest_offset)', instant=True, table=True)], w=12, h=8,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": {"Value": "Messages", "topic": "Topic"}}}])
d.write("05-kafka.json")

# =====================================================================================================
# 6. Redis
# =====================================================================================================
RED_VAR = var_query("redis", 'label_values(redis_up, instance)', "Redis instance")
d = Dash("realboom-prod-redis", "Realboom / Redis", ["cache", "redis"], [RED_VAR],
         description="The two Redis instances: the shared cache and the search-index event stream.")
RI = 'instance=~"$redis"'
d.row("Overview")
d.add("Up", "stat", [tgt('min(redis_up{' + RI + '})')], w=4, h=4, steps=[("red", None), ("green", 1)],
      mappings=[{"type": "value", "options": {"0": {"text": "DOWN", "color": "red"}, "1": {"text": "UP", "color": "green"}}}])
d.add("Connected clients", "stat", [tgt('sum(redis_connected_clients{' + RI + '})')], w=4, h=4)
d.add("Memory used", "stat", [tgt('sum(redis_memory_used_bytes{' + RI + '})')], w=4, h=4, unit="bytes")
d.add("Hit ratio", "gauge",
      [tgt('100 * sum(rate(redis_keyspace_hits_total{' + RI + '}[' + RATE + '])) / clamp_min(sum(rate(redis_keyspace_hits_total{' + RI + '}[' + RATE + '])) + sum(rate(redis_keyspace_misses_total{' + RI + '}[' + RATE + '])), 1)')],
      w=4, h=4, unit="percent", mn=0, mx=100, steps=[("red", None), ("orange", 70), ("green", 90)])
d.add("Keys", "stat", [tgt('sum(redis_db_keys{' + RI + '})')], w=4, h=4)
d.add("Evicted keys (1h)", "stat", [tgt('sum(increase(redis_evicted_keys_total{' + RI + '}[1h]))')], w=4, h=4, steps=[("green", None), ("orange", 1), ("red", 100)])
d.row("Activity")
d.add("Commands / s", "timeseries", [tgt('rate(redis_commands_processed_total{' + RI + '}[' + RATE + '])', "{{instance}}")], w=12, unit="ops")
d.add("Connected clients", "timeseries", [tgt('redis_connected_clients{' + RI + '}', "{{instance}}")], w=12)
d.add("Memory used", "timeseries", [tgt('redis_memory_used_bytes{' + RI + '}', "{{instance}}")], w=12, unit="bytes")
d.add("Keys by database", "timeseries", [tgt('redis_db_keys{' + RI + '}', "{{instance}} {{db}}")], w=12)
d.add("Network in / out", "timeseries",
      [tgt('rate(redis_net_input_bytes_total{' + RI + '}[' + RATE + '])', "{{instance}} in"),
       tgt('rate(redis_net_output_bytes_total{' + RI + '}[' + RATE + '])', "{{instance}} out", ref="B")], w=12, unit="Bps")
d.add("Expired / evicted keys per second", "timeseries",
      [tgt('rate(redis_expired_keys_total{' + RI + '}[' + RATE + '])', "{{instance}} expired"),
       tgt('rate(redis_evicted_keys_total{' + RI + '}[' + RATE + '])', "{{instance}} evicted", ref="B")], w=12, unit="ops")
d.write("06-redis.json")

# =====================================================================================================
# 7. Elasticsearch
# =====================================================================================================
d = Dash("realboom-prod-elasticsearch", "Realboom / Elasticsearch", ["search", "elasticsearch"],
         description="Search cluster health, index size and query/indexing rates.")
d.row("Overview")
d.add("Cluster status", "stat",
      [tgt('max(elasticsearch_cluster_health_status{color="green"}) * 2 + max(elasticsearch_cluster_health_status{color="yellow"})')], w=4, h=4,
      mappings=[{"type": "value", "options": {"2": {"text": "GREEN", "color": "green"}, "1": {"text": "YELLOW", "color": "orange"}, "0": {"text": "RED", "color": "red"}}}],
      steps=[("red", None), ("orange", 1), ("green", 2)])
d.add("Nodes", "stat", [tgt('max(elasticsearch_cluster_health_number_of_nodes)')], w=4, h=4)
d.add("Documents", "stat", [tgt('sum(elasticsearch_indices_docs)')], w=4, h=4)
d.add("Index size", "stat", [tgt('sum(elasticsearch_indices_store_size_bytes)')], w=4, h=4, unit="bytes")
d.add("Unassigned shards", "stat", [tgt('max(elasticsearch_cluster_health_unassigned_shards)')], w=4, h=4, steps=[("green", None), ("orange", 1), ("red", 5)])
d.add("JVM heap used", "gauge",
      [tgt('100 * sum(elasticsearch_jvm_memory_used_bytes{area="heap"}) / sum(elasticsearch_jvm_memory_max_bytes{area="heap"})')],
      w=4, h=4, unit="percent", mn=0, mx=100, steps=RED_AT(75, 90))
d.row("Activity")
d.add("Searches / s", "timeseries", [tgt('sum(rate(elasticsearch_indices_search_query_total[' + RATE + ']))', "queries")], w=12, unit="ops")
d.add("Documents indexed / s", "timeseries", [tgt('sum(rate(elasticsearch_indices_indexing_index_total[' + RATE + ']))', "indexed")], w=12, unit="ops")
d.add("Documents over time", "timeseries", [tgt('sum(elasticsearch_indices_docs)', "documents")], w=12)
d.add("Index size over time", "timeseries", [tgt('sum(elasticsearch_indices_store_size_bytes)', "size")], w=12, unit="bytes")
d.add("JVM heap", "timeseries",
      [tgt('sum(elasticsearch_jvm_memory_used_bytes{area="heap"})', "used"), tgt('sum(elasticsearch_jvm_memory_max_bytes{area="heap"})', "max", ref="B")], w=12, unit="bytes")
d.add("Active shards", "timeseries",
      [tgt('max(elasticsearch_cluster_health_active_shards)', "active"), tgt('max(elasticsearch_cluster_health_unassigned_shards)', "unassigned", ref="B")], w=12)
d.write("07-elasticsearch.json")

# =====================================================================================================
# 8. Host and containers
# =====================================================================================================
d = Dash("realboom-host", "Realboom / Host & Containers", ["infrastructure", "host", "containers"],
         description="The EC2 instance (CPU, memory, disk, network) and every realboom container.")
d.row("Host")
d.add("CPU by mode", "timeseries", [tgt('sum by (mode)(rate(node_cpu_seconds_total{mode!="idle"}[' + RATE + '])) / count(count by (cpu)(node_cpu_seconds_total)) * 100', "{{mode}}")],
      w=12, unit="percent", stack=True, mn=0, mx=100)
d.add("Memory", "timeseries",
      [tgt('node_memory_MemTotal_bytes', "total"), tgt('node_memory_MemTotal_bytes - node_memory_MemAvailable_bytes', "used", ref="B"),
       tgt('node_memory_Cached_bytes', "cache", ref="C"), tgt('node_memory_SwapTotal_bytes - node_memory_SwapFree_bytes', "swap used", ref="D")], w=12, unit="bytes")
d.add("Disk used (/)", "timeseries",
      [tgt('100 - 100 * node_filesystem_avail_bytes{mountpoint="/",fstype!~"tmpfs|overlay"} / node_filesystem_size_bytes{mountpoint="/",fstype!~"tmpfs|overlay"}', "root volume")],
      w=8, unit="percent", mn=0, mx=100, desc="The chart that would have warned you before each 'no space left on device'.")
d.add("Disk free", "stat", [tgt('node_filesystem_avail_bytes{mountpoint="/",fstype!~"tmpfs|overlay"}')], w=4, unit="bytes", steps=[("red", None), ("orange", 5368709120), ("green", 10737418240)])
d.add("Disk I/O", "timeseries",
      [tgt('rate(node_disk_read_bytes_total[' + RATE + '])', "{{device}} read"), tgt('rate(node_disk_written_bytes_total[' + RATE + '])', "{{device}} write", ref="B")], w=12, unit="Bps")
d.add("Network", "timeseries",
      [tgt('rate(node_network_receive_bytes_total{device!~"lo|veth.*|br-.*|docker.*"}[' + RATE + '])', "{{device}} in"),
       tgt('rate(node_network_transmit_bytes_total{device!~"lo|veth.*|br-.*|docker.*"}[' + RATE + '])', "{{device}} out", ref="B")], w=12, unit="Bps")
d.add("Load average", "timeseries", [tgt('node_load1', "1m"), tgt('node_load5', "5m", ref="B"), tgt('node_load15', "15m", ref="C")], w=12)
d.add("Open file descriptors", "timeseries", [tgt('node_filefd_allocated', "allocated")], w=12)
d.row("Containers")
d.add("CPU by container", "timeseries",
      [tgt('sum by (name)(rate(container_cpu_usage_seconds_total{name=~"realboom-.*"}[' + RATE + '])) * 100', "{{name}}")], w=12, h=9, unit="percent")
d.add("Memory by container", "timeseries",
      [tgt('container_memory_working_set_bytes{name=~"realboom-.*"}', "{{name}}")], w=12, h=9, unit="bytes")
d.add("Memory used vs limit", "bargauge",
      [tgt('100 * container_memory_working_set_bytes{name=~"realboom-.*"} / (container_spec_memory_limit_bytes{name=~"realboom-.*"} > 0)', "{{name}}", instant=True)],
      w=12, h=10, unit="percent", mn=0, mx=100, steps=RED_AT(80, 92), desc="Containers near 100% are about to be OOM-killed and restarted.")
d.add("Network by container", "timeseries",
      [tgt('sum by (name)(rate(container_network_receive_bytes_total{name=~"realboom-.*"}[' + RATE + ']))', "{{name}} in")], w=12, h=10, unit="Bps")
d.add("Restarts / redeploys (24h)", "table",
      [tgt('sum by (name)(changes(container_start_time_seconds{name=~"realboom-.*"}[24h])) > 0', instant=True, table=True)], w=12, h=8,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": {"Value": "Restarts", "name": "Container"}}}])
d.add("Container uptime", "table",
      [tgt('time() - container_start_time_seconds{name=~"realboom-.*"}', instant=True, table=True)], w=12, h=8,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True, "id": True, "image": True, "instance": True, "job": True},
                                                          "renameByName": {"Value": "Uptime (s)", "name": "Container"}}}],
      overrides=[{"matcher": {"id": "byName", "options": "Uptime (s)"}, "properties": [{"id": "unit", "value": "s"}]}])
d.write("08-host-containers.json")

# =====================================================================================================
# 9. Application logs (Loki)
# =====================================================================================================
def loki_var(name, query, label, multi=True, include_all=True):
    v = var_query(name, query, label, multi, include_all)
    v["datasource"] = LOKI
    v["query"] = query
    v["definition"] = query
    return v


def textbox_var(name, label):
    return {"name": name, "label": label, "type": "textbox", "query": "", "current": {"text": "", "value": ""}, "hide": 0}


LEVEL_VAR = {"name": "level", "label": "Level", "type": "custom", "multi": True, "includeAll": True, "allValue": ".*",
             "query": "ERROR,WARN,INFO", "current": {"selected": True, "text": "All", "value": "$__all"},
             "options": []}
d = Dash("realboom-logs", "Realboom / Application Logs", ["logs"],
         [loki_var("container", "label_values(container)", "Container"), LEVEL_VAR, textbox_var("search", "Search text")],
         description="Container logs of every realboom service (kept for 3 days). Pick a container, filter by level or type text to search. "
                     "Stack traces are joined into one entry; DEBUG and TRACE lines are not stored.")
SEL = '{container=~"$container", level=~"$level"}'
SEL_ANY = '{container=~"$container"}'
FILTER = ' |~ `(?i)$search`'
d.row("Volume and errors")
d.add("Errors (selected containers, 1h)", "stat",
      [tgt('sum(count_over_time(' + SEL_ANY + ' |~ `\\bERROR\\b` [1h]))', ds=LOKI, instant=True)], w=6, h=4, steps=[("green", None), ("orange", 1), ("red", 50)], ds=LOKI)
d.add("Warnings (1h)", "stat",
      [tgt('sum(count_over_time(' + SEL_ANY + ' |~ `\\bWARN\\b` [1h]))', ds=LOKI, instant=True)], w=6, h=4, ds=LOKI)
d.add("Log lines / s", "stat",
      [tgt('sum(rate(' + SEL_ANY + ' [5m]))', ds=LOKI, instant=True)], w=6, h=4, unit="ops", ds=LOKI)
d.add("Containers logging", "stat",
      [tgt('count(sum by (container)(count_over_time(' + SEL_ANY + ' [15m])))', ds=LOKI, instant=True)], w=6, h=4, ds=LOKI)
d.add("Errors per container", "timeseries",
      [tgt('sum by (container)(count_over_time(' + SEL_ANY + ' |~ `\\bERROR\\b` [$__interval]))', "{{container}}", ds=LOKI)], w=12, h=8, stack=True, ds=LOKI)
d.add("Log volume per container", "timeseries",
      [tgt('sum by (container)(count_over_time(' + SEL_ANY + ' [$__interval]))', "{{container}}", ds=LOKI)], w=12, h=8, stack=True, ds=LOKI,
      desc="A container that suddenly logs far more than usual is usually stuck in a retry loop.")
d.add("Containers with the most errors (1h)", "bargauge",
      [tgt('topk(10, sum by (container)(count_over_time(' + SEL_ANY + ' |~ `\\bERROR\\b` [1h])))', "{{container}}", ds=LOKI, instant=True)], w=24, h=7, ds=LOKI)
d.row("Log stream")
d.add("Logs", "logs", [tgt(SEL + FILTER, ds=LOKI)], w=24, h=16, ds=LOKI)
d.add("Errors and exceptions only", "logs",
      [tgt(SEL_ANY + ' |~ `\\bERROR\\b|Exception`' + FILTER, ds=LOKI)], w=24, h=14, ds=LOKI)
d.write("09-application-logs.json")

# =====================================================================================================
# 10. API gateway & resilience
# =====================================================================================================
d = Dash("realboom-gateway", "Realboom / API Gateway & Resilience", ["gateway", "resilience"],
         description="The single entry point: traffic and errors per route, plus circuit breaker state, rejected calls and retries.")
GW = 'spring_cloud_gateway_requests_seconds_count'
d.row("Traffic per route")
d.add("Requests / s by route", "timeseries", [tgt('sum by (routeId)(rate(' + GW + '[' + RATE + ']))', "{{routeId}}")], w=12, unit="reqps")
d.add("5xx rate by route", "timeseries",
      [tgt('100 * sum by (routeId)(rate(' + GW + '{outcome="SERVER_ERROR"}[' + RATE + '])) / clamp_min(sum by (routeId)(rate(' + GW + '[' + RATE + '])), 0.0001)', "{{routeId}}")],
      w=12, unit="percent", mn=0)
d.add("Average latency by route", "timeseries",
      [tgt('sum by (routeId)(rate(spring_cloud_gateway_requests_seconds_sum[' + RATE + '])) / clamp_min(sum by (routeId)(rate(' + GW + '[' + RATE + '])), 0.0001)', "{{routeId}}")],
      w=12, unit="s")
d.add("Outcome mix", "timeseries", [tgt('sum by (outcome)(rate(' + GW + '[' + RATE + ']))', "{{outcome}}")], w=12, unit="reqps", stack=True)
d.row("Circuit breakers (Resilience4j)")
d.add("Open circuit breakers", "stat", [tgt('count(resilience4j_circuitbreaker_state{state="open"} == 1) or vector(0)')], w=6, h=5, steps=[("green", None), ("red", 1)],
      desc="A route whose downstream service keeps failing is cut off ('open') until it recovers.")
d.add("Calls rejected by open breakers / s", "timeseries",
      [tgt('sum by (name)(rate(resilience4j_circuitbreaker_not_permitted_calls_total[' + RATE + ']))', "{{name}}")], w=9, h=5, unit="ops")
d.add("Failure rate by breaker", "timeseries", [tgt('resilience4j_circuitbreaker_failure_rate{name!=""}', "{{name}}")], w=9, h=5, unit="percent")
d.add("Breaker state", "table", [tgt('resilience4j_circuitbreaker_state == 1', instant=True, table=True)], w=12, h=9,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True, "Value": True, "job": True, "instance": True},
                                                          "renameByName": {"name": "Breaker", "state": "State", "service_name": "Service"}}}])
d.add("Retries / s", "timeseries", [tgt('sum by (name, kind)(rate(resilience4j_retry_calls_total[' + RATE + ']))', "{{name}} {{kind}}")], w=12, h=9, unit="ops")
d.write("10-api-gateway.json")

# =====================================================================================================
# 11. Security & authentication
# =====================================================================================================
d = Dash("realboom-security", "Realboom / Security & Auth", ["security"],
         description="Authentication failures, forbidden requests, rate limiting and login activity across the services.")
H = 'http_server_requests_seconds_count'
d.row("Authentication and authorisation")
d.add("401 Unauthorized / s", "timeseries", [tgt('sum by (service_name)(rate(' + H + '{status="401"}[' + RATE + ']))', "{{service_name}}")], w=8, unit="reqps")
d.add("403 Forbidden / s", "timeseries", [tgt('sum by (service_name)(rate(' + H + '{status="403"}[' + RATE + ']))', "{{service_name}}")], w=8, unit="reqps")
d.add("429 Too Many Requests / s", "timeseries", [tgt('sum by (service_name)(rate(' + H + '{status="429"}[' + RATE + ']))', "{{service_name}}")], w=8, unit="reqps",
      desc="Rate limiting is rejecting callers.")
d.row("Login")
d.add("Login attempts by result", "timeseries",
      [tgt('sum by (status)(rate(' + H + '{uri=~".*/auth/login.*"}[' + RATE + ']))', "{{status}}")], w=12, unit="reqps", stack=True)
d.add("Failed login share", "stat",
      [tgt('100 * sum(rate(' + H + '{uri=~".*/auth/login.*",status=~"401|403"}[15m])) / clamp_min(sum(rate(' + H + '{uri=~".*/auth/login.*"}[15m])), 0.0001)')],
      w=6, h=8, unit="percent", steps=RED_AT(20, 50), decimals=1, desc="Sustained high values may indicate credential stuffing.")
d.add("Logins (1h)", "stat", [tgt('sum(increase(' + H + '{uri=~".*/auth/login.*",status="200"}[1h]))')], w=6, h=8)
d.row("Where it happens")
d.add("Endpoints returning 401 / 403 (1h)", "table",
      [tgt('topk(15, sum by (service_name, method, uri, status)(increase(' + H + '{status=~"401|403"}[1h]))) > 0', instant=True, table=True)], w=24, h=9,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True}, "renameByName": {"Value": "Count (1h)", "service_name": "Service", "uri": "Endpoint", "method": "Method", "status": "Status"}}}])
d.add("Failed login messages in logs", "logs",
      [tgt('{container=~"realboom-.*"} |~ `(?i)bad credentials|invalid credentials|login failed|authentication failed|account locked`', ds=LOKI)], w=24, h=11, ds=LOKI)
d.write("11-security.json")

# =====================================================================================================
# 12. Capacity & forecast
# =====================================================================================================
d = Dash("realboom-capacity", "Realboom / Capacity & Forecast", ["capacity"],
         description="Will we run out of disk, memory or CPU, and when? Built after repeated 'no space left on device' outages.")
ROOT = '{mountpoint="/",fstype!~"tmpfs|overlay"}'
d.row("Disk")
d.add("Hours until the root disk is full", "stat",
      [tgt('(node_filesystem_avail_bytes' + ROOT + ' / (-deriv(node_filesystem_avail_bytes' + ROOT + '[6h]))) / 3600 > 0')], w=6, h=5, unit="h", decimals=0,
      steps=[("red", None), ("orange", 24), ("green", 72)], desc="Based on the last 6 hours. 'No data' means free space is not shrinking.")
d.add("Free space now", "stat", [tgt('node_filesystem_avail_bytes' + ROOT)], w=6, h=5, unit="bytes", steps=[("red", None), ("orange", 5368709120), ("green", 10737418240)])
d.add("Disk used % with 24 h forecast", "timeseries",
      [tgt('100 - 100 * node_filesystem_avail_bytes' + ROOT + ' / node_filesystem_size_bytes' + ROOT, "used now"),
       tgt('100 - 100 * predict_linear(node_filesystem_avail_bytes' + ROOT + '[6h], 86400) / node_filesystem_size_bytes' + ROOT, "predicted in 24h", ref="B")],
      w=12, h=5, unit="percent", mn=0, mx=100)
d.add("Container writable-layer size (top 10)", "bargauge",
      [tgt('topk(10, container_fs_usage_bytes{name=~"realboom-.*"})', "{{name}}", instant=True)], w=12, h=9, unit="bytes",
      desc="Files written inside a container (logs, temp). A big value here means something is writing to its own filesystem.")
d.add("Container disk growth (top 10, 6h)", "bargauge",
      [tgt('topk(10, deriv(container_fs_usage_bytes{name=~"realboom-.*"}[6h]) * 86400)', "{{name}}", instant=True)], w=12, h=9, unit="bytes",
      desc="Bytes per day each container is adding to its own filesystem.")
d.row("Memory and CPU headroom")
d.add("Memory headroom by container", "bargauge",
      [tgt('(container_spec_memory_limit_bytes{name=~"realboom-.*"} > 0) - container_memory_working_set_bytes{name=~"realboom-.*"}', "{{name}}", instant=True)],
      w=12, h=11, unit="bytes", desc="Smallest values are closest to being OOM-killed.")
d.add("JVM heap headroom by service", "bargauge",
      [tgt('sum by (service_name)(jvm_memory_max_bytes{area="heap"}) - sum by (service_name)(jvm_memory_used_bytes{area="heap"})', "{{service_name}}", instant=True)],
      w=12, h=11, unit="bytes")
d.add("Host memory available", "timeseries", [tgt('node_memory_MemAvailable_bytes', "available"), tgt('node_memory_SwapTotal_bytes - node_memory_SwapFree_bytes', "swap used", ref="B")], w=12, unit="bytes")
d.add("Host CPU, peak per hour", "timeseries",
      [tgt('max_over_time((100 - avg(rate(node_cpu_seconds_total{mode="idle"}[5m])) * 100)[1h:5m])', "peak CPU % (1h window)")], w=12, unit="percent", mn=0, mx=100)
d.row("Observability data growth")
d.add("Prometheus storage", "timeseries", [tgt('prometheus_tsdb_storage_blocks_bytes', "blocks"), tgt('prometheus_tsdb_head_series', "active series", ref="B")], w=12)
d.add("Log ingestion (GB per day, estimated)", "timeseries",
      [tgt('sum(rate(loki_distributor_bytes_received_total[1h])) * 86400 / 1e9', "GB/day")], w=12, unit="short", decimals=2,
      desc="Loki keeps 72 hours, so storage is roughly three times this figure.")
d.write("12-capacity.json")

# =====================================================================================================
# 13. Log failure patterns (Loki)
# =====================================================================================================
SIGS = [
    ("Out of disk", "No space left on device"),
    ("Out of memory", "OutOfMemoryError|java.lang.OutOfMemory"),
    ("Startup failure", "APPLICATION FAILED TO START|Application run failed|BeanCreationException"),
    ("Connection refused", "Connection refused|ConnectException"),
    ("Timeouts", "TimeoutException|timed out|Read timed out|SocketTimeout"),
    ("DB connection pool", "HikariPool.*(Timeout|timeout)|Connection is not available"),
    ("DB migration", "FlywayException|Flyway.*(failed|error)|Migration .* failed"),
    ("Kafka", "KafkaException|Failed to construct kafka|No resolvable bootstrap"),
    ("Eureka registration", "Cannot execute request on any known server|registration failed"),
    ("Auth / JWT", "JwtException|SignatureException|Invalid JWT|ExpiredJwt"),
    ("Config / property", "Could not resolve placeholder|IllegalStateException"),
]
sig_options = ",".join(name + " : " + rx for name, rx in SIGS)
SIG_VAR = {"name": "signature", "label": "Failure signature", "type": "custom", "multi": False, "includeAll": False,
           "query": sig_options, "current": {"selected": True, "text": SIGS[0][0], "value": SIGS[0][1]}, "options": []}
d = Dash("realboom-log-patterns", "Realboom / Log Failure Patterns", ["logs", "failures"],
         [loki_var("container", "label_values(container)", "Container"), SIG_VAR],
         description="Counts the known ways the platform has failed (disk, memory, startup, connections, database, Kafka, Eureka, auth) "
                     "straight from the container logs, so a recurring problem is visible at a glance.")
d.row("Failures in the last hour")
sig_targets = []
for i, (name, rx) in enumerate(SIGS):
    sig_targets.append(tgt('sum(count_over_time({container=~"$container"} |~ `' + rx + '` [1h]))', name, ref=chr(65 + i), ds=LOKI, instant=True))
d.add("Occurrences by failure type (1h)", "bargauge", sig_targets, w=24, h=10, ds=LOKI, steps=[("green", None), ("orange", 1), ("red", 20)])
d.row("Over time")
d.add("Failure signature: matches over time", "timeseries",
      [tgt('sum by (container)(count_over_time({container=~"$container"} |~ `$signature` [$__interval]))', "{{container}}", ds=LOKI)], w=12, h=8, stack=True, ds=LOKI)
d.add("Failure signature: containers affected (24h)", "bargauge",
      [tgt('topk(10, sum by (container)(count_over_time({container=~"$container"} |~ `$signature` [24h])))', "{{container}}", ds=LOKI, instant=True)], w=12, h=8, ds=LOKI)
d.row("The log lines")
d.add("Matching log lines", "logs", [tgt('{container=~"$container"} |~ `$signature`', ds=LOKI)], w=24, h=16, ds=LOKI)
d.write("13-log-patterns.json")

# =====================================================================================================
# 14. Observability stack health
# =====================================================================================================
d = Dash("realboom-stack-health", "Realboom / Observability Stack Health", ["observability"],
         description="Is the monitoring itself working: scrape targets, collector, Prometheus, Loki and Alloy.")
d.row("Scrape targets")
d.add("Targets up", "stat", [tgt('sum(up)')], w=4, h=4, steps=[("red", None), ("green", 1)])
d.add("Targets down", "stat", [tgt('count(up == 0) or vector(0)')], w=4, h=4, steps=[("green", None), ("red", 1)])
d.add("Active metric series", "stat", [tgt('prometheus_tsdb_head_series')], w=4, h=4)
d.add("Samples ingested / s", "stat", [tgt('rate(prometheus_tsdb_head_samples_appended_total[' + RATE + '])')], w=4, h=4, unit="ops")
d.add("Rule evaluation failures", "stat", [tgt('sum(increase(prometheus_rule_evaluation_failures_total[1h])) or vector(0)')], w=4, h=4, steps=[("green", None), ("red", 1)])
d.add("Prometheus storage", "stat", [tgt('prometheus_tsdb_storage_blocks_bytes')], w=4, h=4, unit="bytes")
d.add("Target status", "table", [tgt('up', instant=True, table=True)], w=12, h=10,
      transformations=[{"id": "organize", "options": {"excludeByName": {"Time": True, "__name__": True},
                                                          "renameByName": {"Value": "Up", "job": "Job", "instance": "Instance"}}}],
      overrides=[{"matcher": {"id": "byName", "options": "Up"}, "properties": [
          {"id": "mappings", "value": [{"type": "value", "options": {"0": {"text": "DOWN", "color": "red"}, "1": {"text": "UP", "color": "green"}}}]},
          {"id": "custom.cellOptions", "value": {"type": "color-text"}}]}])
d.add("Scrape duration by job", "timeseries", [tgt('scrape_duration_seconds', "{{job}}")], w=12, h=10, unit="s")
d.row("Metrics pipeline (OpenTelemetry Collector)")
d.add("Metric points accepted / s", "timeseries", [tgt('sum(rate(otelcol_receiver_accepted_metric_points_total[' + RATE + ']))', "accepted")], w=8, unit="ops")
d.add("Metric points refused / s", "timeseries", [tgt('sum(rate(otelcol_receiver_refused_metric_points_total[' + RATE + ']))', "refused")], w=8, unit="ops",
      desc="Should be 0. Refusals mean the collector is overloaded (memory limiter).")
d.add("Collector memory", "timeseries", [tgt('otelcol_process_memory_rss', "rss")], w=8, unit="bytes")
d.row("Logs pipeline (Alloy and Loki)")
d.add("Log lines sent by Alloy / s", "timeseries", [tgt('sum(rate(loki_write_sent_entries_total[' + RATE + ']))', "sent")], w=8, unit="ops")
d.add("Log lines dropped / s", "timeseries", [tgt('sum by (reason)(rate(loki_write_dropped_entries_total[' + RATE + ']))', "{{reason}}")], w=8, unit="ops",
      desc="Should be 0. Loki refusing data (rate limit) shows here.")
d.add("Loki ingested lines / s", "timeseries", [tgt('sum(rate(loki_distributor_lines_received_total[' + RATE + ']))', "lines")], w=8, unit="ops")
d.write("14-stack-health.json")

# =====================================================================================================
# 15. Service drilldown
# =====================================================================================================
d = Dash("realboom-service", "Realboom / Service Drilldown", ["services", "drilldown"],
         [var_query("service", "label_values(process_uptime_seconds, service_name)", "Service", multi=False, include_all=False),
          loki_var("container", "label_values(container)", "Container (for logs)", multi=False, include_all=False)],
         description="One service end to end: golden signals, JVM health and its own logs. Pick the service, then its container for the log panel.")
S1 = 'service_name="$service"'
d.row("Golden signals")
d.add("Requests / s", "stat", [tgt('sum(rate(http_server_requests_seconds_count{' + S1 + '}[' + RATE + ']))')], w=4, h=4, unit="reqps")
d.add("5xx rate", "stat", [tgt('100 * sum(rate(http_server_requests_seconds_count{' + S1 + ',status=~"5.."}[' + RATE + '])) / clamp_min(sum(rate(http_server_requests_seconds_count{' + S1 + '}[' + RATE + '])), 0.0001)')],
      w=4, h=4, unit="percent", steps=RED_AT(1, 5), decimals=2)
d.add("Avg latency", "stat", [tgt('sum(rate(http_server_requests_seconds_sum{' + S1 + '}[' + RATE + '])) / clamp_min(sum(rate(http_server_requests_seconds_count{' + S1 + '}[' + RATE + '])), 0.0001)')],
      w=4, h=4, unit="s", decimals=3)
d.add("p95 latency", "stat", [tgt('histogram_quantile(0.95, sum by (le)(rate(http_server_requests_seconds_bucket{' + S1 + '}[' + RATE + '])))')], w=4, h=4, unit="s", decimals=3)
d.add("Heap used", "gauge", [tgt('100 * sum(jvm_memory_used_bytes{area="heap",' + S1 + '}) / sum(jvm_memory_max_bytes{area="heap",' + S1 + '})')], w=4, h=4, unit="percent", mn=0, mx=100, steps=RED_AT(75, 90))
d.add("Uptime", "stat", [tgt('max(process_uptime_seconds{' + S1 + '})')], w=4, h=4, unit="s")
d.add("Requests / s by status", "timeseries", [tgt('sum by (status)(rate(http_server_requests_seconds_count{' + S1 + '}[' + RATE + ']))', "{{status}}")], w=8, unit="reqps", stack=True)
d.add("Latency by endpoint (avg)", "timeseries",
      [tgt('topk(6, sum by (uri)(rate(http_server_requests_seconds_sum{' + S1 + '}[' + RATE + '])) / clamp_min(sum by (uri)(rate(http_server_requests_seconds_count{' + S1 + '}[' + RATE + '])), 0.0001))', "{{uri}}")],
      w=8, unit="s")
d.add("Heap and non-heap", "timeseries",
      [tgt('sum by (area)(jvm_memory_used_bytes{' + S1 + '})', "{{area}} used")], w=8, unit="bytes")
d.row("Runtime")
d.add("CPU", "timeseries", [tgt('100 * process_cpu_usage{' + S1 + '}', "process"), tgt('100 * system_cpu_usage{' + S1 + '}', "system", ref="B")], w=8, unit="percent", mn=0)
d.add("Threads", "timeseries", [tgt('jvm_threads_live_threads{' + S1 + '}', "live")], w=8)
d.add("GC pause time / s", "timeseries", [tgt('sum(rate(jvm_gc_pause_seconds_sum{' + S1 + '}[' + RATE + ']))', "GC")], w=8, unit="s")
d.add("DB pool (active / pending)", "timeseries",
      [tgt('hikaricp_connections_active{' + S1 + '}', "active {{pool}}"), tgt('hikaricp_connections_pending{' + S1 + '}', "pending {{pool}}", ref="B")], w=12)
d.add("Errors and warnings logged / s", "timeseries",
      [tgt('sum by (level)(rate(logback_events_total{level=~"error|warn",' + S1 + '}[' + RATE + ']))', "{{level}}")], w=12, unit="ops")
d.row("Logs")
d.add("Service logs (filter by level in the Application Logs dashboard)", "logs",
      [tgt('{container="$container"}', ds=LOKI)], w=24, h=16, ds=LOKI)
d.write("15-service-drilldown.json")

# =====================================================================================================
# 16. External availability & TLS
# =====================================================================================================
d = Dash("realboom-external", "Realboom / External Availability & TLS", ["availability", "tls"],
         description="Is the site reachable the way a user reaches it, how fast, and when does the HTTPS certificate expire.")
d.row("Availability")
d.add("Probes succeeding", "stat", [tgt('sum(probe_success)')], w=4, h=4, steps=[("red", None), ("green", 1)])
d.add("Probes failing", "stat", [tgt('count(probe_success == 0) or vector(0)')], w=4, h=4, steps=[("green", None), ("red", 1)])
d.add("Slowest probe", "stat", [tgt('max(probe_duration_seconds)')], w=4, h=4, unit="s", decimals=2, steps=[("green", None), ("orange", 1), ("red", 3)])
d.add("Certificate expires in (days)", "stat", [tgt('min((probe_ssl_earliest_cert_expiry - time()) / 86400)')], w=6, h=4, unit="d", decimals=0,
      steps=[("red", None), ("orange", 14), ("green", 30)], desc="Let's Encrypt renews automatically at 30 days; below 14 means renewal is failing.")
d.add("HTTP status", "stat", [tgt('max by (instance)(probe_http_status_code)', "{{instance}}")], w=6, h=4)
d.add("Probe success over time", "timeseries", [tgt('probe_success', "{{instance}}")], w=12, h=8, mn=0, mx=1)
d.add("Response time by target", "timeseries", [tgt('probe_duration_seconds', "{{instance}}")], w=12, h=8, unit="s")
d.add("Time spent per phase", "timeseries",
      [tgt('probe_http_duration_seconds{phase!=""}', "{{instance}} {{phase}}")], w=24, h=8, unit="s", stack=True)
d.add("Probe table", "table", [tgt('probe_success', instant=True, table=True), tgt('(probe_ssl_earliest_cert_expiry - time()) / 86400', ref="B", instant=True, table=True)], w=24, h=8,
      transformations=[{"id": "joinByField", "options": {"byField": "instance", "mode": "outer"}},
                       {"id": "organize", "options": {"excludeByName": {"Time 1": True, "Time 2": True, "job 1": True, "job 2": True, "__name__ 1": True, "__name__ 2": True},
                                                          "renameByName": {"instance": "Target", "Value #A": "Up", "Value #B": "Cert days left"}}}])
d.write("16-external-tls.json")

# =====================================================================================================
# 17. Edge traffic (nginx access log, via Loki)
# =====================================================================================================
d = Dash("realboom-edge", "Realboom / Edge Traffic (nginx)", ["edge", "nginx", "logs"],
         description="What users hit at the front door, per hostname: traffic, errors and response time, from nginx's JSON access log. "
                     "Needs the log_format and access_log lines from nginx-realboom.conf on the server.")
ACC = '{job="nginx",stream="access"}'
d.row("Traffic and errors")
d.add("Requests / s", "stat", [tgt('sum(rate(' + ACC + ' | json [5m]))', ds=LOKI, instant=True)], w=4, h=4, unit="reqps", decimals=2, ds=LOKI)
d.add("5xx rate (1h)", "stat",
      [tgt('100 * sum(count_over_time(' + ACC + ' | json | status >= 500 [1h])) / clamp_min(sum(count_over_time(' + ACC + ' | json [1h])), 1)', ds=LOKI, instant=True)],
      w=4, h=4, unit="percent", decimals=2, steps=RED_AT(1, 5), ds=LOKI)
d.add("4xx rate (1h)", "stat",
      [tgt('100 * sum(count_over_time(' + ACC + ' | json | status >= 400 | status < 500 [1h])) / clamp_min(sum(count_over_time(' + ACC + ' | json [1h])), 1)', ds=LOKI, instant=True)],
      w=4, h=4, unit="percent", decimals=2, ds=LOKI)
d.add("p95 response time (5m)", "stat",
      [tgt('quantile_over_time(0.95, ' + ACC + ' | json | unwrap rt [5m])', ds=LOKI, instant=True)], w=4, h=4, unit="s", decimals=3, steps=[("green", None), ("orange", 1), ("red", 3)], ds=LOKI)
d.add("Requests (1h)", "stat", [tgt('sum(count_over_time(' + ACC + ' | json [1h]))', ds=LOKI, instant=True)], w=4, h=4, ds=LOKI)
d.add("Hostnames served", "stat", [tgt('count(sum by (host)(count_over_time(' + ACC + ' | json [1h])))', ds=LOKI, instant=True)], w=4, h=4, ds=LOKI)
d.add("Requests / s by hostname", "timeseries",
      [tgt('sum by (host)(rate(' + ACC + ' | json [$__interval]))', "{{host}}", ds=LOKI)], w=12, unit="reqps", ds=LOKI)
d.add("Status codes", "timeseries",
      [tgt('sum by (status)(count_over_time(' + ACC + ' | json [$__interval]))', "{{status}}", ds=LOKI)], w=12, stack=True, ds=LOKI)
d.add("5xx by hostname", "timeseries",
      [tgt('sum by (host)(count_over_time(' + ACC + ' | json | status >= 500 [$__interval]))', "{{host}}", ds=LOKI)], w=12, ds=LOKI)
d.add("Response time p95 by hostname", "timeseries",
      [tgt('quantile_over_time(0.95, ' + ACC + ' | json | unwrap rt [$__interval]) by (host)', "{{host}}", ds=LOKI)], w=12, unit="s", ds=LOKI)
d.row("Who and what")
d.add("Top endpoints (1h)", "bargauge",
      [tgt('topk(10, sum by (uri)(count_over_time(' + ACC + ' | json [1h])))', "{{uri}}", ds=LOKI, instant=True)], w=12, h=9, ds=LOKI)
d.add("Endpoints returning 5xx (1h)", "bargauge",
      [tgt('topk(10, sum by (host, uri)(count_over_time(' + ACC + ' | json | status >= 500 [1h])))', "{{host}} {{uri}}", ds=LOKI, instant=True)], w=12, h=9, ds=LOKI,
      steps=[("green", None), ("orange", 1), ("red", 20)])
d.add("Busiest client addresses (1h)", "bargauge",
      [tgt('topk(10, sum by (remote)(count_over_time(' + ACC + ' | json [1h])))', "{{remote}}", ds=LOKI, instant=True)], w=12, h=9, ds=LOKI,
      desc="A single address with a huge share can be a bot, a scraper or an attack.")
d.add("Data sent to clients", "timeseries",
      [tgt('sum by (host)(sum_over_time(' + ACC + ' | json | unwrap bytes [$__interval]))', "{{host}}", ds=LOKI)], w=12, h=9, unit="bytes", ds=LOKI)
d.row("Log lines")
d.add("Failed and error requests", "logs", [tgt(ACC + ' | json | status >= 400', ds=LOKI)], w=24, h=12, ds=LOKI)
d.add("nginx error log", "logs", [tgt('{job="nginx",stream="error"}', ds=LOKI)], w=24, h=10, ds=LOKI)
d.write("17-edge-traffic.json")

# =====================================================================================================
# 18. Capacity and authentication (CPU / memory / DB pool sizing per service, plus the UAM business metrics)
# =====================================================================================================
# Works for any Java service through $service (and $container for the cAdvisor panels). The business row only has data for UAM.
# Metric names after the Micrometer -> OTLP -> collector Prometheus exporter conversion: dots become underscores, counters get
# _total, timers/histograms get the _seconds unit suffix (the services export with base-time-unit=seconds), e.g.
# uam.auth.login.attempts -> uam_auth_login_attempts_total, uam.auth.login.duration -> uam_auth_login_duration_seconds_bucket.
SVC_ONE = var_query("service", "label_values(process_uptime_seconds, service_name)", "Service", multi=False, include_all=False)
SVC_ONE["current"] = {"selected": True, "text": "uam", "value": "uam"}
CONT_ONE = var_query("container", 'label_values(container_memory_working_set_bytes{name=~"realboom-.*"}, name)',
                     "Container (cAdvisor panels)", multi=False, include_all=False)
CONT_ONE["current"] = {"selected": True, "text": "realboom-prod-uam-container", "value": "realboom-prod-uam-container"}
d = Dash("realboom-capacity-auth", "Realboom / Capacity & Auth (per service)", ["capacity", "uam", "services"], [SVC_ONE, CONT_ONE],
         description="Sizing view of one service: CPU cores used and headroom against the 65% scaling target, memory (post-GC live set, "
                     "container working set vs limit), CPU throttling, database pool pressure, and the UAM authentication metrics. "
                     "Pick the service and its container. CPU and memory limits come from cAdvisor; the container must have limits set.")
CN = 'name="$container"'
CPU_CORES = 'process_cpu_usage{' + SVC + '} * system_cpu_count{' + SVC + '}'
REQ_RATE = 'sum(rate(http_server_requests_seconds_count{' + SVC + ',uri!~".*/actuator.*"}[' + RATE + ']))'
d.row("CPU capacity")
d.add("CPU cores used now", "stat", [tgt('sum(' + CPU_CORES + ')')], w=4, h=4, decimals=2,
      desc="process_cpu_usage x system_cpu_count: cores the JVM is really burning.")
d.add("CPU limit (cores)", "stat", [tgt('max(container_spec_cpu_quota{' + CN + '} / container_spec_cpu_period{' + CN + '})')], w=4, h=4, decimals=2,
      desc="From cAdvisor: the container's --cpus value. No data when the container has no CPU limit.")
d.add("CPU used % of limit", "gauge", [tgt('100 * max(process_cpu_usage{' + SVC + '})')], w=4, h=4, unit="percent", mn=0, mx=100, steps=RED_AT(65, 80),
      desc="65% is the autoscaling target used in the sizing guide; 80% fires the ServiceCpuSaturated alert.")
d.add("Headroom to the 65% target", "stat", [tgt('100 * (1 - max(process_cpu_usage{' + SVC + '}) / 0.65)')], w=4, h=4, unit="percent", decimals=0,
      steps=[("red", None), ("orange", 10), ("green", 30)], desc="Negative means the service already runs above the target.")
d.add("CPU-seconds per request", "stat", [tgt('sum(' + CPU_CORES + ') / clamp_min(' + REQ_RATE + ', 0.0001)')], w=4, h=4, unit="s", decimals=4,
      desc="Cores used divided by requests/s. Only meaningful under steady load; the load test gives the real figure.")
d.add("Requests / s per core used", "stat", [tgt(REQ_RATE + ' / clamp_min(sum(' + CPU_CORES + '), 0.0001)')], w=4, h=4, unit="reqps", decimals=1)
d.add("CPU cores used vs limit", "timeseries",
      [tgt('sum by (service_name)(' + CPU_CORES + ')', "used"),
       tgt('max(container_spec_cpu_quota{' + CN + '} / container_spec_cpu_period{' + CN + '})', "container limit", ref="B"),
       tgt('0.65 * max(container_spec_cpu_quota{' + CN + '} / container_spec_cpu_period{' + CN + '})', "65% target", ref="C")], w=12, unit="short", mn=0)
d.add("Process vs system CPU %", "timeseries",
      [tgt('100 * process_cpu_usage{' + SVC + '}', "process {{service_name}}"), tgt('100 * system_cpu_usage{' + SVC + '}', "system {{service_name}}", ref="B"),
       tgt('vector(65)', "scaling target 65%", ref="C")], w=12, unit="percent", mn=0)
d.add("Requests / s and CPU cores used", "timeseries",
      [tgt(REQ_RATE, "requests/s"), tgt('sum(' + CPU_CORES + ')', "cores used", ref="B")], w=12,
      desc="The two lines should move together; cores rising faster than requests means each request got more expensive.")
d.add("Projected requests / s at 65% of the CPU limit", "timeseries",
      [tgt('0.65 * max(container_spec_cpu_quota{' + CN + '} / container_spec_cpu_period{' + CN + '}) * ' + REQ_RATE + ' / clamp_min(sum(' + CPU_CORES + '), 0.0001)',
           "per instance")], w=12, unit="reqps", mn=0,
      desc="Linear extrapolation of today's CPU cost per request. It is an estimate, not a capacity: confirm it with the load test.")
d.row("Memory")
d.add("Live set after GC vs max old generation", "timeseries",
      [tgt('jvm_gc_live_data_size_bytes{' + SVC + '}', "live set {{service_name}}"), tgt('jvm_gc_max_data_size_bytes{' + SVC + '}', "max old gen {{service_name}}", ref="B")],
      w=8, unit="bytes", mn=0, desc="A live set that keeps growing after every full GC is a leak (soak test).")
d.add("Live set % of max old generation", "timeseries",
      [tgt('100 * jvm_gc_live_data_size_bytes{' + SVC + '} / jvm_gc_max_data_size_bytes{' + SVC + '}', "{{service_name}}")], w=8, unit="percent", mn=0, mx=100)
d.add("GC pause time ratio", "timeseries",
      [tgt('sum by (service_name)(rate(jvm_gc_pause_seconds_sum{' + SVC + '}[' + RATE + ']))', "{{service_name}}")], w=8, unit="percentunit", mn=0,
      desc="Share of wall time stopped for GC. Above 10% fires GcPauseRatioHigh.")
d.add("Allocation and promotion rate", "timeseries",
      [tgt('sum by (service_name)(rate(jvm_gc_memory_allocated_bytes_total{' + SVC + '}[' + RATE + ']))', "allocated {{service_name}}"),
       tgt('sum by (service_name)(rate(jvm_gc_memory_promoted_bytes_total{' + SVC + '}[' + RATE + ']))', "promoted {{service_name}}", ref="B")], w=8, unit="Bps", mn=0)
d.add("Container working set vs memory limit", "timeseries",
      [tgt('container_memory_working_set_bytes{' + CN + '}', "working set"), tgt('container_spec_memory_limit_bytes{' + CN + '} > 0', "limit", ref="B")],
      w=8, unit="bytes", mn=0, desc="Needs cAdvisor and a --memory limit on the container.")
d.add("Container memory used % of limit", "timeseries",
      [tgt('100 * container_memory_working_set_bytes{' + CN + '} / (container_spec_memory_limit_bytes{' + CN + '} > 0)', "working set %")], w=8,
      unit="percent", mn=0, mx=100, steps=RED_AT(80, 92))
d.add("Memory outside the heap and JVM pools", "timeseries",
      [tgt('container_memory_working_set_bytes{' + CN + '} - on() sum(jvm_memory_committed_bytes{' + SVC + '})', "native / thread stacks / other"),
       tgt('sum by (id)(jvm_memory_used_bytes{area="nonheap",' + SVC + '})', "{{id}}", ref="B"),
       tgt('sum(jvm_buffer_memory_used_bytes{id="direct",' + SVC + '})', "direct buffers", ref="C")], w=12, unit="bytes",
      desc="Working set minus committed JVM memory: what MaxRAMPercentage must leave free for the container.")
d.add("CPU throttling", "timeseries",
      [tgt('100 * sum(rate(container_cpu_cfs_throttled_periods_total{' + CN + '}[' + RATE + '])) / clamp_min(sum(rate(container_cpu_cfs_periods_total{' + CN + '}[' + RATE + '])), 0.0001)',
           "periods throttled %")], w=12, unit="percent", mn=0, mx=100, steps=RED_AT(10, 25),
      desc="Share of scheduling periods in which the container hit its CPU limit and was paused. Needs cAdvisor's CFS metrics and a CPU limit.")
d.row("Database pool pressure (HikariCP)")
d.add("Connections active / idle / max", "timeseries",
      [tgt('sum by (pool)(hikaricp_connections_active{' + SVC + '})', "active {{pool}}"), tgt('sum by (pool)(hikaricp_connections_idle{' + SVC + '})', "idle {{pool}}", ref="B"),
       tgt('max by (pool)(hikaricp_connections_max{' + SVC + '})', "max {{pool}}", ref="C")], w=8, mn=0)
d.add("Threads waiting for a connection", "timeseries",
      [tgt('max by (pool)(hikaricp_connections_pending{' + SVC + '})', "pending {{pool}}")], w=8, mn=0, desc="Sustained above 0: the pool, not the CPU, limits throughput.")
d.add("Pool utilisation %", "timeseries",
      [tgt('100 * max by (pool)(hikaricp_connections_active{' + SVC + '}) / max by (pool)(hikaricp_connections_max{' + SVC + '})', "{{pool}}")], w=8,
      unit="percent", mn=0, mx=100, steps=RED_AT(70, 90))
d.add("Connection acquire time (average)", "timeseries",
      [tgt('sum by (pool)(rate(hikaricp_connections_acquire_seconds_sum{' + SVC + '}[' + RATE + '])) / clamp_min(sum by (pool)(rate(hikaricp_connections_acquire_seconds_count{' + SVC + '}[' + RATE + '])), 0.0001)', "{{pool}}")],
      w=8, unit="s", mn=0, desc="Time a request waits for a free connection. Above 50 ms fires HikariAcquireSlow.")
d.add("Connection usage time (average)", "timeseries",
      [tgt('sum by (pool)(rate(hikaricp_connections_usage_seconds_sum{' + SVC + '}[' + RATE + '])) / clamp_min(sum by (pool)(rate(hikaricp_connections_usage_seconds_count{' + SVC + '}[' + RATE + '])), 0.0001)', "{{pool}}")],
      w=8, unit="s", mn=0, desc="How long a request holds a connection (query time). Slow queries show here first.")
d.add("Connections busy on average (Little's law)", "timeseries",
      [tgt('sum by (pool)(rate(hikaricp_connections_usage_seconds_sum{' + SVC + '}[' + RATE + ']))', "{{pool}}")], w=8, mn=0,
      desc="Average number of connections in use = connection-seconds per second. Compare with the pool maximum when sizing.")
d.add("Connection timeouts / s", "timeseries",
      [tgt('sum by (pool)(rate(hikaricp_connections_timeout_total{' + SVC + '}[' + RATE + ']))', "{{pool}}")], w=12, unit="ops", mn=0)
d.add("Repository calls / s (top 10)", "timeseries",
      [tgt('topk(10, sum by (repository, method)(rate(spring_data_repository_invocations_seconds_count{' + SVC + '}[' + RATE + '])))', "{{repository}}.{{method}}")],
      w=12, unit="ops", mn=0, desc="Spring Data timers (management.metrics.data.repository.autotime.enabled). Empty if the service does not export them.")
d.row("UAM authentication (only the UAM service exports these)")
ATT = 'uam_auth_login_attempts_total{' + SVC + '}'
LDUR = 'uam_auth_login_duration_seconds'
d.add("Login failure ratio (5m)", "stat",
      [tgt('sum(rate(uam_auth_login_attempts_total{' + SVC + ',result="failure"}[5m])) / clamp_min(sum(rate(' + ATT + '[5m])), 0.0001)')], w=4, h=4,
      unit="percentunit", steps=[("green", None), ("orange", 0.3), ("red", 0.5)])
d.add("Logins / s (success)", "stat", [tgt('sum(rate(uam_auth_login_attempts_total{' + SVC + ',result="success"}[' + RATE + ']))')], w=4, h=4, unit="ops", decimals=2)
d.add("Lockouts (1h)", "stat", [tgt('sum(increase(uam_auth_lockouts_total{' + SVC + '}[1h]))')], w=4, h=4, steps=[("green", None), ("orange", 5), ("red", 20)])
d.add("Audit persist errors (1h)", "stat", [tgt('sum(increase(uam_auth_audit_persist_errors_total{' + SVC + '}[1h]))')], w=4, h=4, steps=[("green", None), ("red", 1)])
d.add("JWT rejections / s", "stat", [tgt('sum(rate({__name__=~"uam_jwt_validation_failures(_total)+",' + SVC + '}[' + RATE + ']))')], w=4, h=4, unit="ops", decimals=2)
d.add("Users created (24h)", "stat", [tgt('sum(increase(uam_users_created_total{' + SVC + ',result="success"}[24h]))')], w=4, h=4)
d.add("Login attempts / s by result", "timeseries", [tgt('sum by (result)(rate(' + ATT +'[' + RATE + ']))', "{{result}}")], w=8, unit="ops", stack=True,
      desc="uam.auth.login.attempts: credentials accepted (success) or refused (failure).")
d.add("Login latency percentiles (successful)", "timeseries",
      [tgt('histogram_quantile(' + str(q) + ', sum by (le)(rate(' + LDUR + '_bucket{' + SVC + ',result="success"}[' + RATE + '])))', n) for q, n in ((0.5, "p50"), (0.95, "p95"), (0.99, "p99"))],
      w=8, unit="s", mn=0, desc="uam.auth.login.duration; dominated by password hashing CPU. Buckets exist only on versions that publish the histogram.")
d.add("Logins / s by outcome (timer)", "timeseries",
      [tgt('sum by (result)(rate(' + LDUR + '_count{' + SVC + '}[' + RATE + ']))', "{{result}}")], w=8, unit="ops", stack=True,
      desc="success, mfa_required, rejected (business refusal), error (unexpected).")
d.add("Average login duration by outcome", "timeseries",
      [tgt('sum by (result)(rate(' + LDUR + '_sum{' + SVC + '}[' + RATE + '])) / clamp_min(sum by (result)(rate(' + LDUR + '_count{' + SVC + '}[' + RATE + '])), 0.0001)', "{{result}}")],
      w=8, unit="s", mn=0)
d.add("Token refresh / s by result", "timeseries",
      [tgt('sum by (result)(rate(uam_auth_refresh_attempts_total{' + SVC + '}[' + RATE + ']))', "{{result}}")], w=8, unit="ops", stack=True)
d.add("Token refresh latency (p95 and average)", "timeseries",
      [tgt('histogram_quantile(0.95, sum by (le)(rate(uam_auth_refresh_duration_seconds_bucket{' + SVC + ',result="success"}[' + RATE + '])))', "p95"),
       tgt('sum(rate(uam_auth_refresh_duration_seconds_sum{' + SVC + '}[' + RATE + '])) / clamp_min(sum(rate(uam_auth_refresh_duration_seconds_count{' + SVC + '}[' + RATE + '])), 0.0001)', "average", ref="B")],
      w=8, unit="s", mn=0)
d.add("OTP sent / s by channel and result", "timeseries",
      [tgt('sum by (channel, result)(rate(uam_otp_send_total{' + SVC + '}[' + RATE + ']))', "{{channel}} {{result}}")], w=8, unit="ops")
d.add("OTP verified / s by channel and result", "timeseries",
      [tgt('sum by (channel, result)(rate(uam_otp_verify_total{' + SVC + '}[' + RATE + ']))', "{{channel}} {{result}}")], w=8, unit="ops")
d.add("Account lockouts / s", "timeseries",
      [tgt('sum(rate(uam_auth_lockouts_total{' + SVC + '}[' + RATE + ']))', "locked out"),
       tgt('sum(rate(uam_auth_lockout_active_total{' + SVC + '}[' + RATE + ']))', "blocked while locked", ref="B"),
       tgt('sum(rate(uam_auth_lockout_admin_unlock_total{' + SVC + '}[' + RATE + ']))', "admin unlock", ref="C")], w=8, unit="ops")
d.add("JWT validation failures / s by reason", "timeseries",
      [tgt('sum by (reason)(rate({__name__=~"uam_jwt_validation_failures(_total)+",' + SVC + '}[' + RATE + ']))', "{{reason}}")], w=8, unit="ops", stack=True,
      desc="reason: expired, malformed, invalid_signature, other.")
d.add("Auth audit events / s and persist errors", "timeseries",
      [tgt('sum by (event)(rate(uam_auth_audit_events_total{' + SVC + '}[' + RATE + ']))', "{{event}}"),
       tgt('sum by (event)(rate(uam_auth_audit_persist_errors_total{' + SVC + '}[' + RATE + ']))', "PERSIST ERROR {{event}}", ref="B")], w=8, unit="ops")
d.add("Users created / s by result", "timeseries",
      [tgt('sum by (result)(rate(uam_users_created_total{' + SVC + '}[' + RATE + ']))', "{{result}}")], w=12, unit="ops")
d.add("Outbound circuit state (0 closed, 1 half open, 2 open)", "timeseries",
      [tgt('max by (name)(uam_dependency_circuit_state{' + SVC + '})', "{{name}}")], w=12, mn=0, mx=2,
      desc="NMS / DMS call breakers. keycloak, oidc-provider and google-identity breakers appear on the API Gateway & Resilience dashboard (resilience4j_*).")
d.write("18-capacity-auth.json")

print("wrote dashboards to", OUT)
