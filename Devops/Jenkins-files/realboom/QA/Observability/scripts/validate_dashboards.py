#!/usr/bin/env python3
"""Checks that the provisioned Grafana dashboards actually show data.

For every panel query in every dashboard it asks Grafana's data source proxy (Prometheus / Loki) to run the query and reports
  OK     - the query returned data
  EMPTY  - valid query, no data (service not deployed / metric named differently / nothing happened yet)
  ERROR  - the data source rejected the query
For EMPTY Prometheus queries it also suggests metric names that exist and look similar (usually a naming difference).

Only the standard library is needed.  Usage (on the server, or in Jenkins on the host):

    GRAFANA_URL=http://localhost:3010 GRAFANA_USER=admin GRAFANA_PASSWORD=... python3 validate_dashboards.py
    ... python3 validate_dashboards.py --only realboom-jvm          # one dashboard by uid
    ... python3 validate_dashboards.py --verbose                    # list OK panels too
Exit code 0 when nothing is in ERROR (EMPTY is a warning, never a failure).
"""
import argparse
import base64
import difflib
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

GRAFANA = os.environ.get("GRAFANA_URL", "http://localhost:3010").rstrip("/")
AUTH = base64.b64encode((os.environ.get("GRAFANA_USER", "admin") + ":" + os.environ.get("GRAFANA_PASSWORD", "admin")).encode()).decode()
EXPECTED_DASHBOARDS = 17


def api(path, params=None):
    url = GRAFANA + path + ("?" + urllib.parse.urlencode(params) if params else "")
    req = urllib.request.Request(url, headers={"Authorization": "Basic " + AUTH, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode())


def ds_get(uid, path, params):
    return api("/api/datasources/proxy/uid/" + uid + path, params)


def metric_names():
    try:
        return set(ds_get("prometheus", "/api/v1/label/__name__/values", None)["data"])
    except Exception:
        return set()


def label_values(uid, label):
    try:
        if uid == "prometheus":
            return ds_get(uid, "/api/v1/label/" + label + "/values", None)["data"]
        return ds_get(uid, "/loki/api/v1/label/" + label + "/values", None)["data"]
    except Exception:
        return []


def variable_values(dash):
    """A concrete value for every dashboard variable, so the queries can run."""
    values = {}
    for v in dash.get("templating", {}).get("list", []):
        name, kind = v["name"], v.get("type")
        if kind == "textbox":
            values[name] = ""
        elif kind == "custom":
            cur = v.get("current", {}).get("value")
            values[name] = cur if cur not in (None, "$__all") else ".*"
        elif kind == "query" and not v.get("includeAll"):
            # single-select variable (service drilldown): use the first real value
            q = v.get("query")
            q = q if isinstance(q, str) else q.get("query", "")
            m = re.match(r"label_values\((?:.*,\s*)?(\w+)\)", q or "")
            ds = (v.get("datasource") or {}).get("uid", "prometheus")
            vals = label_values(ds, m.group(1)) if m else []
            values[name] = vals[0] if vals else ".*"
        else:
            values[name] = ".*"
    return values


def render(expr, variables):
    expr = (expr.replace("$__rate_interval", "5m").replace("$__interval", "5m")
            .replace("$__range", "1h").replace("$__auto", "5m"))
    for k, v in sorted(variables.items(), key=lambda kv: -len(kv[0])):
        expr = expr.replace("${" + k + "}", v).replace("$" + k, v)
    return expr


def run_query(ds_uid, ds_type, expr):
    if ds_type == "loki":
        now = int(time.time())
        data = ds_get(ds_uid, "/loki/api/v1/query_range",
                      {"query": expr, "start": (now - 3600) * 10 ** 9, "end": now * 10 ** 9, "limit": 1, "step": 300})
    else:
        data = ds_get(ds_uid, "/api/v1/query", {"query": expr})
    if data.get("status") != "success":
        raise RuntimeError(str(data)[:200])
    res = data["data"]["result"]
    return len(res)


def suggestions(expr, known):
    out = []
    for tok in set(re.findall(r"\b[a-zA-Z_][a-zA-Z0-9_:]{5,}\b", expr)):
        if tok in known or "_" not in tok:
            continue
        near = difflib.get_close_matches(tok, known, n=2, cutoff=0.7)
        if near:
            out.append(tok + " -> " + ", ".join(near))
        elif not tok.startswith(("sum", "count", "rate", "increase", "histogram", "topk", "clamp", "predict", "label", "max", "min", "avg", "deriv", "changes")):
            out.append(tok + " (no similar metric found)")
    return out[:3]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only")
    ap.add_argument("--verbose", action="store_true")
    args = ap.parse_args()

    try:
        hits = api("/api/search", {"type": "dash-db", "limit": 200})
    except urllib.error.URLError as e:
        print("Cannot reach Grafana at %s: %s" % (GRAFANA, e)); return 2
    boards = [h for h in hits if h.get("tags") and "realboom" in h["tags"]]
    print("Dashboards provisioned in Grafana: %d (expected %d)%s" % (len(boards), EXPECTED_DASHBOARDS,
          "" if len(boards) >= EXPECTED_DASHBOARDS else "  <-- some are missing: check the Grafana log for provisioning errors"))
    known = metric_names()
    totals = {"OK": 0, "EMPTY": 0, "ERROR": 0}
    for b in sorted(boards, key=lambda x: x["title"]):
        if args.only and b["uid"] != args.only:
            continue
        dash = api("/api/dashboards/uid/" + b["uid"])["dashboard"]
        variables = variable_values(dash)
        lines = []
        for p in dash["panels"]:
            for t in p.get("targets", []):
                ds = t.get("datasource") or p.get("datasource") or {}
                uid, typ = ds.get("uid", "prometheus"), ds.get("type", "prometheus")
                expr = render(t.get("expr", ""), variables)
                if not expr.strip():
                    continue
                try:
                    n = run_query(uid, typ, expr)
                    status, note = ("OK", "%d series" % n) if n else ("EMPTY", "")
                except Exception as e:
                    status, note = "ERROR", str(e)[:160]
                totals[status] += 1
                if status != "OK" or args.verbose:
                    hint = ""
                    if status == "EMPTY" and typ == "prometheus":
                        s = suggestions(expr, known)
                        hint = ("   ~ " + "; ".join(s)) if s else ""
                    lines.append("   %-5s %-46s %s%s" % (status, (p.get("title") or "")[:46], note, hint))
        print("\n== %s  (%s)" % (b["title"], b["uid"]))
        print("\n".join(lines) if lines else "   all panels return data")
    print("\nSummary: %d OK, %d EMPTY, %d ERROR" % (totals["OK"], totals["EMPTY"], totals["ERROR"]))
    print("EMPTY is normal for things that have not happened (alerts, open breakers, restarts) or services not deployed yet.")
    return 1 if totals["ERROR"] else 0


if __name__ == "__main__":
    sys.exit(main())
