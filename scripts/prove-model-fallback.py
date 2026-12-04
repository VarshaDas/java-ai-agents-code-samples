#!/usr/bin/env python3
"""
Proves runtime model failover from the client response and the Jaeger trace.

Runs three requests against POST /demo/chat/resilient, each with a pre-generated W3C traceparent
header so the trace ID is known before the request:
  1. normal               (X-Simulate-Outage: false) → expect primary, circuit CLOSED
  2. simulated outage     (X-Simulate-Outage: true)  → expect secondary-fallback, HTTP 200
  3. after circuit opens  (X-Simulate-Outage: false) → expect primary rejected (CallNotPermittedException),
                                                        secondary-fallback, HTTP 200
The circuit is reset to CLOSED first, so every run starts the same way.

Usage:  python3 scripts/prove-model-fallback.py ["prompt"]
Env:    APP_URL (default http://localhost:8081), JAEGER_URL (default http://localhost:16686)
Standard library only.
"""
import json
import os
import secrets
import sys
import time
import urllib.error
import urllib.request

APP = os.environ.get("APP_URL", "http://localhost:8081")
JAEGER = os.environ.get("JAEGER_URL", "http://localhost:16686")
# Neutral prompt: these demo clients have no RAG or tools, so product questions would get made-up answers.
DEFAULT_PROMPT = "In one sentence, why should an app have a fallback AI model?"


def http(method, path, body=None, headers=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(f"{APP}{path}", data=data, method=method,
                                 headers={"Content-Type": "application/json", **(headers or {})})
    start = time.time()
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            return resp.status, time.time() - start, json.load(resp)
    except urllib.error.HTTPError as e:
        return e.code, time.time() - start, {}


def fetch_trace(trace_id, wait_s=30):
    """Spans are exported in batches, so poll until the HTTP root span has arrived."""
    deadline = time.time() + wait_s
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(f"{JAEGER}/api/traces/{trace_id}", timeout=10) as resp:
                data = json.load(resp).get("data") or []
            if data and any(s["operationName"].startswith("http ") for s in data[0]["spans"]):
                time.sleep(2)  # let the last batch land
                with urllib.request.urlopen(f"{JAEGER}/api/traces/{trace_id}", timeout=10) as resp:
                    return json.load(resp)["data"][0]
        except urllib.error.HTTPError:
            pass  # 404 until the first span arrives
        time.sleep(2)
    return None


def tags(span):
    return {t["key"]: t["value"] for t in span["tags"]}


def print_trace(trace):
    spans = {s["spanID"]: s for s in trace["spans"]}

    def depth(s):
        d = 0
        while s and s["references"]:
            s = spans.get(s["references"][0]["spanID"])
            d += 1
        return d

    # The root has a parent reference (our traceparent), so find it by its HTTP operation name.
    root = next(s for s in trace["spans"] if s["operationName"].startswith("http "))
    rt = tags(root)
    print(f"  root: {root['operationName']}  status={rt.get('status')}  outcome={rt.get('outcome')}"
          f"  error={bool(rt.get('error'))}  harness.fallback.used={rt.get('harness.fallback.used', '-')}"
          f"  harness.fallback.reason={rt.get('harness.fallback.reason', '-')}")
    for s in sorted(trace["spans"], key=lambda s: s["startTime"]):
        name = s["operationName"]
        if not (name.startswith("harness.") or name.startswith("chat ")):
            continue
        t = tags(s)
        extra = []
        if t.get("error"):
            extra.append("ERROR")
        for k in ("harness.model", "harness.circuit.state", "harness.fallback.reason"):
            if k in t:
                extra.append(f"{k}={t[k]}")
        if "gen_ai.usage.total_tokens" in t:
            extra.append(f"tokens={t['gen_ai.usage.total_tokens']}")
        exc = next((f["value"] for log in s.get("logs", []) for f in log["fields"]
                    if f["key"] in ("exception.message", "message")), None)
        if exc:
            extra.append(f"exception={str(exc)[:70]}")
        print(f"  {'  ' * depth(s)}{name}  {s['duration'] / 1000:6.0f} ms  {'  '.join(extra)}")


def run_step(n, label, prompt, outage):
    trace_id = secrets.token_hex(16)
    headers = {"traceparent": f"00-{trace_id}-{secrets.token_hex(8)}-01",
               "X-Simulate-Outage": "true" if outage else "false"}
    status, latency, body = http("POST", "/demo/chat/resilient", {"message": prompt}, headers)
    print(f"\n── Step {n}: {label}   (X-Simulate-Outage: {'true' if outage else 'false'})")
    print(f"HTTP status  : {status}")
    print(f"Latency      : {latency:.1f} s")
    print(f"modelPath    : {body.get('modelPath')}   model={body.get('model')}")
    print(f"fallback     : {body.get('fallbackReason') or '-'}")
    print(f"circuitState : {body.get('circuitState')}   (after the call)")
    print(f"tokensUsed   : {body.get('tokensUsed')}")
    print(f"Answer       : {(body.get('answer') or '').replace(chr(10), ' ')[:140]}")
    print(f"Jaeger       : {JAEGER}/trace/{trace_id}")
    trace = fetch_trace(trace_id)
    if trace:
        print_trace(trace)
    else:
        print(f"  (no trace {trace_id} in Jaeger after 30 s)")
    return status, body


def main():
    prompt = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_PROMPT
    print(f"Prompt: {prompt}")
    status, _, body = http("POST", "/demo/chat/resilient/circuit/reset")
    print(f"Circuit reset → {body.get('circuitState')} (HTTP {status})")

    results = [
        run_step(1, "normal request", prompt, outage=False),
        run_step(2, "simulated primary outage", prompt, outage=True),
        run_step(3, "after the circuit opened", prompt, outage=False),
    ]

    expected = [("primary", None), ("secondary-fallback", "RuntimeException"),
                ("secondary-fallback", "CallNotPermittedException")]
    print("\n── Verdict")
    for i, ((status, body), (path, reason)) in enumerate(zip(results, expected), 1):
        ok = status == 200 and body.get("modelPath") == path and body.get("fallbackReason") == reason
        print(f"  Step {i}: HTTP {status}  {body.get('modelPath')}  {body.get('fallbackReason') or '-'}"
              f"  circuit={body.get('circuitState')}  {'✔' if ok else '✘ expected ' + path + ' / ' + str(reason)}")
    user_errors = sum(1 for status, _ in results if status != 200)
    print(f"  User-facing errors: {user_errors} of {len(results)}")


if __name__ == "__main__":
    main()
