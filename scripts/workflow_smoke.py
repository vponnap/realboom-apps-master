#!/usr/bin/env python3
"""
Smoke test for the Workflow API, run against a deployed gateway. Needs Python 3 only (no packages).

    WORKFLOW_BASE_URL=https://rider.thebridaldesire.com/api/v1/rider/workflow/workflow \\
    WORKFLOW_TOKEN=<a SUPER_ADMIN bearer token> \\
    python scripts/workflow_smoke.py

WORKFLOW_BASE_URL is the gateway address of the Workflow service, ending in /workflow (the path Rider_Web calls).
WORKFLOW_TOKEN is the login token of a super admin (copy it from the browser: Application -> Local storage, or from a
login response). The test starts one request of the bundled generic-review flow with subject type SMOKE_TEST, comments
on it, completes it, reads its history and the report, and prints a line per step. It leaves one finished request
behind (subject type SMOKE_TEST, easy to spot); it changes no flow and sends no notification to real people
(the generic-review flow notifies nobody unless you gave it step settings).
Exit code 0 = every step passed.
"""
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("WORKFLOW_BASE_URL", "").rstrip("/")
TOKEN = os.environ.get("WORKFLOW_TOKEN", "")
FLOW = os.environ.get("WORKFLOW_SMOKE_FLOW", "generic-review")

failures = []


def call(method, path, body=None, expect=(200, 201)):
    url = BASE + path
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(url, data=data, method=method, headers={
        "Authorization": "Bearer " + TOKEN,
        "Content-Type": "application/json",
        "Accept": "application/json",
    })
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            status, text = response.status, response.read().decode()
    except urllib.error.HTTPError as error:
        status, text = error.code, error.read().decode()
    except Exception as error:  # DNS, TLS, refused...
        return 0, {"errorMsg": str(error)}
    try:
        payload = json.loads(text) if text else {}
    except ValueError:
        payload = {"raw": text[:200]}
    return status, payload


def step(name, ok, detail=""):
    print(("PASS  " if ok else "FAIL  ") + name + (("  -  " + detail) if detail else ""))
    if not ok:
        failures.append(name)


def main():
    if not BASE or not TOKEN:
        print(__doc__)
        return 2

    status, payload = call("GET", "/definitions/settings")
    step("reach the Workflow service through the gateway (settings)", status == 200, "HTTP %s %s" % (status, payload.get("errorMsg", "")))
    if status != 200:
        return 1

    status, payload = call("GET", "/definitions")
    keys = [d.get("key") for d in (payload.get("object") or [])]
    step("list flows", status == 200 and FLOW in keys, "flows: %s" % ", ".join(keys))

    status, payload = call("POST", "/processes/%s/instances" % FLOW, {
        "subjectType": "SMOKE_TEST", "subjectId": "smoke-%s" % os.getpid(), "callbackUrl": "http://localhost/none"})
    instance = (payload.get("object") or {}).get("instanceId")
    step("start a request", status in (200, 201) and bool(instance), "HTTP %s" % status)
    if not instance:
        return 1

    status, payload = call("GET", "/tasks?subjectType=SMOKE_TEST&q=smoke-%s&size=5" % os.getpid())
    tasks = [t for t in (payload.get("object") or []) if t.get("processInstanceId") == instance]
    step("find its open task (search + paging)", status == 200 and len(tasks) == 1, "found %d" % len(tasks))
    if not tasks:
        return 1
    task_id = tasks[0]["taskId"]

    status, _ = call("POST", "/tasks/%s/comments" % task_id, {"text": "smoke test comment"})
    step("comment on the task", status in (200, 201), "HTTP %s" % status)

    status, _ = call("POST", "/tasks/%s/complete" % task_id, {"variables": {"decision": "APPROVED"}, "comment": "smoke test"})
    step("complete it (APPROVED)", status == 200, "HTTP %s" % status)

    status, payload = call("GET", "/instances/%s/timeline" % instance)
    timeline = payload.get("object") or {}
    types = [e.get("type") for e in timeline.get("entries", [])]
    step("history shows who did what", status == 200 and "COMPLETED" in types and "COMMENT" in types and timeline.get("outcome") == "APPROVED",
         "entries: %s, outcome: %s" % (",".join(types), timeline.get("outcome")))

    status, payload = call("GET", "/reports/summary")
    totals = (payload.get("object") or {}).get("totals") or {}
    step("report summary", status == 200 and totals.get("started", 0) >= 1, "started=%s finished=%s" % (totals.get("started"), totals.get("finished")))

    status, payload = call("GET", "/tasks/%s/comments" % task_id)
    step("read the comments back", status == 200 and any("smoke" in (c.get("text") or "") for c in (payload.get("object") or [])))

    print()
    if failures:
        print("%d step(s) failed: %s" % (len(failures), "; ".join(failures)))
        return 1
    print("All steps passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
