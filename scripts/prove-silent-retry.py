#!/usr/bin/env python3
"""
Proves the "silent retry loop" from Jaeger evidence.

For one request it:
  1. sends our own W3C traceparent header, so the server-side trace has a trace ID we chose,
  2. records the HTTP status the client saw,
  3. fetches exactly that trace from Jaeger's API and prints the evidence:
     root span status and error flag, every tool call span (error, duration, exception message),
     and tokens per model call.

Usage:
  python3 scripts/prove-silent-retry.py booking-naive
  python3 scripts/prove-silent-retry.py booking-hardened "Book a ride with code DEC-5-BLR for Rahul"
Env: APP_URL (default http://localhost:8081), JAEGER_URL (default http://localhost:16686)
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
DEFAULT_PROMPT = "Book a unicorn ride in BLR on Dec 5, 2026 for Rahul"


def call_endpoint(endpoint, prompt, trace_id):
    body = json.dumps({"message": prompt}).encode()
    req = urllib.request.Request(
        f"{APP}/demo/chat/{endpoint}", data=body, method="POST",
        headers={"Content-Type": "application/json",
                 "traceparent": f"00-{trace_id}-{secrets.token_hex(8)}-01"})
    start = time.time()
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            status, payload = resp.status, json.load(resp)
    except urllib.error.HTTPError as e:
        status, payload = e.code, {}
    return status, time.time() - start, payload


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


def main():
    endpoint = sys.argv[1] if len(sys.argv) > 1 else "booking-naive"
    prompt = sys.argv[2] if len(sys.argv) > 2 else DEFAULT_PROMPT
    trace_id = secrets.token_hex(16)

    print(f"Endpoint : POST /demo/chat/{endpoint}")
    print(f"Prompt   : {prompt}")
    print(f"Trace ID : {trace_id}   ({JAEGER}/trace/{trace_id})\n")

    status, latency, payload = call_endpoint(endpoint, prompt, trace_id)
    answer = (payload.get("answer") or "").replace("\n", " ")
    print("── What the client saw")
    print(f"HTTP status : {status}")
    print(f"Latency     : {latency:.1f} s")
    print(f"Answer      : {answer[:220]}\n")

    trace = fetch_trace(trace_id)
    if not trace:
        print(f"No trace {trace_id} in Jaeger after 30 s. Is the app exporting to {JAEGER}?")
        sys.exit(2)
    spans = sorted(trace["spans"], key=lambda s: s["startTime"])
    root = next(s for s in spans if s["operationName"].startswith("http "))
    root_tags = tags(root)
    tool_spans = [s for s in spans if s["operationName"].startswith("tool_call")]
    chat_spans = [s for s in spans if s["operationName"].startswith("chat ")]
    # Spring AI turns a tool exception into the tool result, so the span stays otel.status_code=OK.
    # The failure is only visible in the result text (needs spring.ai.tools.observations.include-content=true).
    def failed(span):
        t = tags(span)
        result = str(t.get("spring.ai.tool.call.result", ""))
        return bool(t.get("error")) or "Bad Request" in result or result.lstrip('"').startswith("Invalid")
    failed_tools = [s for s in tool_spans if failed(s)]
    content_on = any("spring.ai.tool.call.result" in tags(s) for s in tool_spans)

    print("── What Jaeger recorded")
    print(f"Root span   : {root['operationName']}  status={root_tags.get('status', root_tags.get('http.status_code'))}"
          f"  error={bool(root_tags.get('error'))}  outcome={root_tags.get('outcome')}")
    print(f"Spans       : {len(spans)} total, {len(chat_spans)} model calls, {len(tool_spans)} tool calls\n")

    print("Tool calls:")
    for i, s in enumerate(tool_spans, 1):
        t = tags(s)
        state = "FAILED" if failed(s) else "ok"
        print(f"  #{i} {t.get('spring.ai.tool.definition.name', s['operationName'])}"
              f"  {s['duration'] / 1000:6.0f} ms  span status={t.get('otel.status_code', '?'):5} {state:6}"
              f"  args={t.get('spring.ai.tool.call.arguments', '-')}  result={str(t.get('spring.ai.tool.call.result', '-'))[:80]}")
    if tool_spans and not content_on:
        print("  (tool arguments/results not exported; run with spring.ai.tools.observations.include-content=true to see them)")

    print("\nTokens per model call (each retry re-sends the whole conversation):")
    total = 0
    for i, s in enumerate(chat_spans, 1):
        t = tags(s)
        tok = int(t.get("gen_ai.usage.total_tokens", 0))
        total += tok
        print(f"  call {i}: input={t.get('gen_ai.usage.input_tokens')}  output={t.get('gen_ai.usage.output_tokens')}  total={tok}")
    print(f"  sum   : {total} tokens\n")

    # Ground truth is the tool result, not the model's wording; fall back to the answer if content capture is off.
    booked = any(str(tags(s).get("spring.ai.tool.call.result", "")).lstrip('"').startswith("CONFIRMED")
                 for s in tool_spans) if content_on else ("UB-" in answer.upper() and "BOOKED" in answer.upper())
    print("── Verdict")
    print(f"  HTTP 200 to the client ............ {'yes' if status == 200 else 'NO (' + str(status) + ')'}")
    print(f"  Root span marked as error ......... {'yes' if root_tags.get('error') else 'no'}")
    print(f"  Tool spans marked as error ........ {sum(1 for s in tool_spans if tags(s).get('error'))} of {len(tool_spans)}")
    print(f"  Failed tool calls inside the trace  {len(failed_tools)} of {len(tool_spans)}")
    print(f"  Booking created ................... {'yes' if booked else 'no'}")
    if status == 200 and not root_tags.get("error") and failed_tools:
        print("  → SILENT FAILURE: HTTP 200, no span marked as error; the failures are only visible in the tool results.")


if __name__ == "__main__":
    main()
