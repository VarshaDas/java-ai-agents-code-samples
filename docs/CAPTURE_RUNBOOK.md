# Capture Runbook: The Silent Dashboard Failure

Step-by-step guide for capturing the screenshots and terminal output for the talk. It uses the current behavior of the two booking endpoints as-is:

| Endpoint | Tool | What happens |
|---|---|---|
| `POST /demo/chat/booking-naive` | `naiveCreateBooking`: vague contract, throws `400 Bad Request: Invalid bookingCode` | HTTP 200, no booking. When the model calls the tool, the failed call is recorded as a span with `otel.status_code=OK`. |
| `POST /demo/chat/booking-hardened` | `hardenedCreateBooking`: typed record, explicit format, actionable error | HTTP 200, `CONFIRMED: UB-20261205-BLR for Rahul` on the first call |

**The point the proofs make:** the request returns HTTP 200, the root span says `outcome=SUCCESS`, no span is marked as an error, and the app logs nothing, even though the tool threw an `IllegalArgumentException`. Spring AI turns the exception into the tool's result before the span closes, so the failure is visible only in the tool result text.

You need 3 terminal windows and a browser:
- **Terminal 1** runs the app.
- **Terminal 2** runs the commands below.
- The **browser** shows Jaeger at http://localhost:16686.

Run every command from the project root (the folder that contains `pom.xml` and `scripts/`).

---

## 0. Start everything

**Terminal 2: AWS session and a clean Jaeger**
```bash
cd <project root>
aws login --profile demo-varsha
aws sts get-caller-identity --profile demo-varsha --query Arn --output text

# Jaeger keeps traces in memory; restarting it gives an empty store for clean screenshots
docker restart jaeger 2>/dev/null || docker run -d --name jaeger -p 16686:16686 -p 4318:4318 jaegertracing/all-in-one
mkdir -p docs/captures
```

**Terminal 1: the app on port 8082 with tool content capture**
```bash
cd <project root>
eval "$(aws configure export-credentials --profile demo-varsha --format env)"
./mvnw spring-boot:run \
  -Dspring-boot.run.arguments="--server.port=8082 --spring.ai.tools.observations.include-content=true" \
  2>&1 | tee /tmp/demo-app.log
```
Wait until you see `Started BedrockApplication`. Leave this terminal running.

> ⚠️ **`--spring.ai.tools.observations.include-content=true` is for demo capture only.**
> It exports tool arguments and results (user input such as names) as span attributes in Jaeger.
> Without it, the tool span shows only `otel.status_code=OK` and the failure leaves no trace at all.
> Never enable it in production or with real user data.

---

## 1. Pre-flight check

**Terminal 2:**
```bash
export APP_URL=http://localhost:8082

# Jaeger UI is up → expect 200
curl -s -o /dev/null -w 'Jaeger UI: %{http_code}\n' http://localhost:16686/

# App is up → expect {"status":"UP"}
curl -s $APP_URL/actuator/health; echo

# Content capture flag is on → expect 1 (or more)
ps -ax | grep -v grep | grep -c "include-content=true"

# AWS credentials work from the app → expect a booking answer, not HTTP 500
curl -s -o /dev/null -w 'Hardened endpoint: HTTP %{http_code}\n' -X POST $APP_URL/demo/chat/booking-hardened \
  -H "Content-Type: application/json" -d '{"message":"Book a unicorn ride in BLR on Dec 5, 2026 for Rahul"}'
```

| Check | Expected |
|---|---|
| Jaeger UI | `Jaeger UI: 200` |
| Health | `{"status":"UP"}` |
| Content capture | `1` or more |
| Hardened endpoint | `HTTP 200` |

If the hardened check returns `HTTP 500`, the AWS session expired. See [Troubleshooting](#troubleshooting). The `aws login` session is short-lived, so do the captures soon after logging in.

The pre-flight call itself creates one hardened trace. That's fine; Proof 3 uses the trace ID printed in Proof 1.

---

## 2. Proof 1: Terminal output (`prove-silent-retry.py`)

The script sends its own W3C `traceparent` header, so it knows the trace ID before the request. It then prints what the client saw and what Jaeger recorded for that exact trace.

### 2a. Naive: repeat until the model calls the tool
Nova 2 Lite often asks the user for a booking code instead of calling the tool (about 4 in 5 runs). That run proves nothing about the tool, so this loop re-runs until a run contains the failed tool call:
```bash
for i in $(seq 1 10); do
  python3 scripts/prove-silent-retry.py booking-naive | tee docs/captures/proof1-naive.txt
  grep -q "SILENT FAILURE" docs/captures/proof1-naive.txt && break
  grep -q "^HTTP status : 200" docs/captures/proof1-naive.txt \
    || { echo ">>> Not HTTP 200: stop and check Terminal 1 (expired AWS session?)"; break; }
  echo; echo ">>> Attempt $i: the model asked a question instead of calling the tool. Retrying..."; echo
done
export NAIVE_ID=$(awk '/^Trace ID/ {print $4}' docs/captures/proof1-naive.txt)
echo "NAIVE_ID=$NAIVE_ID"
```
Take the screenshot of the last run, the one ending in `→ SILENT FAILURE`.

### 2b. Hardened: default prompt
```bash
python3 scripts/prove-silent-retry.py booking-hardened | tee docs/captures/proof1-hardened.txt
export HARDENED_ID=$(awk '/^Trace ID/ {print $4}' docs/captures/proof1-hardened.txt)
echo "HARDENED_ID=$HARDENED_ID"
```

### 2c. Hardened: ambiguous code
```bash
python3 scripts/prove-silent-retry.py booking-hardened "Book a ride with code DEC-5-BLR for Rahul" \
  | tee docs/captures/proof1-hardened-ambiguous.txt
```
In earlier runs the model built `UB-20261205-BLR` directly (1 tool call). If it sends `DEC-5-BLR` first, you get 2 tool calls: the actionable error, then the corrected code. Both are fine to show.

### What to highlight in the terminal screenshot

| Line | Naive (2a) | Hardened (2b, 2c) |
|---|---|---|
| `HTTP status :` | `200` | `200` |
| `Root span   :` | `status=200  error=False  outcome=SUCCESS` | `status=200  error=False  outcome=SUCCESS` |
| `#1 naiveCreateBooking … span status=OK FAILED … result=400 Bad Request: Invalid bookingCode` | ✅ highlight | n/a |
| `#1 hardenedCreateBooking … span status=OK ok … result="CONFIRMED: UB-20261205-BLR for Rahul"` | n/a | ✅ highlight |
| `HTTP 200 to the client ............` | `yes` | `yes` |
| `Tool spans marked as error ........` | `0 of 1` | `0 of 1` |
| `Failed tool calls inside the trace` | `1 of 1` | `0 of 1` |
| `Booking created ...................` | **`no`** | **`yes`** |
| `→ SILENT FAILURE: …` | ✅ highlight | not printed |

The key contrast: both paths print the same `HTTP 200`, `outcome=SUCCESS` and `Tool spans marked as error 0`, but only one booking was made.

---

## 3. Proof 2: Jaeger "all green, zero errors" search

This proves that a standard APM error filter misses the failure.

1. Open http://localhost:16686 and click **Search** in the top bar.
2. **Service:** `unicorn-chat-agent`
3. **Operation:** `http post /demo/chat/booking-naive`
4. **Tags:** `error=true`
5. **Lookback:** `Last 15 Minutes`
6. Click **Find Traces**. The result list is empty: no traces match.
7. 📸 **Screenshot A:** the filled-in search form plus the empty result.
8. Clear the **Tags** field (leave everything else) and click **Find Traces** again. Now the naive traces from Proof 1 appear, none of them marked red.
9. 📸 **Screenshot B:** the same search without `error=true`, showing the traces exist.

Screenshot A next to B makes the point: the traces are there, and the error filter finds none of them.

> If Screenshot A shows results, they are older failed requests (for example from an expired AWS session).
> Run `docker restart jaeger`, repeat Proof 1, then search again.

---

## 4. Proof 3: Trace waterfall and span tags

### 4a. Naive trace
```bash
echo "http://localhost:16686/trace/$NAIVE_ID"
```
Open that URL.

1. The **timeline** shows the waterfall. The `tool_call naive-create-booking` bar is about 500 ms long (the simulated slow backend) and is not red.
2. Click the row **`http post /demo/chat/booking-naive`** to expand it, then click **Tags**. Highlight:
   ```
   status    = 200
   outcome   = SUCCESS
   exception = none
   ```
3. Click the row **`tool_call naive-create-booking`** to expand it, then click **Tags**. Highlight:
   ```
   otel.status_code           = OK
   spring.ai.tool.call.arguments = {"bookingCode": "...", "riderName": "Rahul"}
   spring.ai.tool.call.result    = 400 Bad Request: Invalid bookingCode
   ```
   The span has no **Logs** section, which means no exception event was recorded.
4. 📸 **Screenshot C:** both spans expanded with their tags visible. Zoom the browser out (Cmd −) if they don't fit.

### 4b. Hardened trace, side by side
```bash
echo "http://localhost:16686/trace/$HARDENED_ID"
```
1. Open the URL in a **second browser window** and place the two windows side by side.
2. Expand **`tool_call hardened-create-booking`** → **Tags**. Highlight:
   ```
   otel.status_code              = OK
   spring.ai.tool.call.arguments = {"request": {"bookingCode": "UB-20261205-BLR", "riderName": "Rahul"}}
   spring.ai.tool.call.result    = "CONFIRMED: UB-20261205-BLR for Rahul"
   ```
3. 📸 **Screenshot D:** naive (left) and hardened (right). Both show `otel.status_code = OK` and the root span `status=200`; only the result text differs.

---

## 5. Proof 4: App log check and trace backup

### 5a. App log
**Terminal 2** (the app in Terminal 1 writes to `/tmp/demo-app.log`):
```bash
echo "ERROR lines in app log:        $(grep -c 'ERROR' /tmp/demo-app.log)"
echo "Lines mentioning 'Bad Request': $(grep -c 'Bad Request' /tmp/demo-app.log)"
echo "Lines with IllegalArgument:     $(grep -c 'IllegalArgumentException' /tmp/demo-app.log)"
```
Expected: `0`, `0`, `0`. The exception is not logged at any level.

Use `grep -c 'ERROR'` exactly as written. The log has ANSI color codes around the level (`\e[34mERROR\e[0;39m`), so a pattern with spaces such as `' ERROR '` never matches and always prints a false `0`.
This check does catch real errors: an expired AWS session, for example, adds ERROR lines. If you see any, read them before taking the screenshot, because the zero only proves something if the run was otherwise clean.

📸 **Screenshot E:** this output. Optionally include Terminal 1 scrolled to the request time, showing no stack trace.

### 5b. Save the raw evidence
```bash
curl -s "http://localhost:16686/api/traces/$NAIVE_ID"    | python3 -m json.tool > docs/silent-failure-trace.json
curl -s "http://localhost:16686/api/traces/$HARDENED_ID" | python3 -m json.tool > docs/hardened-success-trace.json

# Confirm the files hold the evidence
grep -c '"400 Bad Request: Invalid bookingCode"\|400 Bad Request: Invalid bookingCode' docs/silent-failure-trace.json
grep -c 'CONFIRMED: UB-20261205-BLR for Rahul' docs/hardened-success-trace.json
```
Both counts should be `1` or more. The JSON files keep the full trace after Jaeger restarts (its storage is in memory).

The trace JSON contains the demo prompt and tool arguments (the name "Rahul"). That's demo data; don't capture traces with real user data this way.

---

## 6. Runtime model failover captures

Uses the same Terminal 1 app (port 8082) and Jaeger. Tool content capture is not needed for this demo.

> The credentials exported by `aws configure export-credentials` expire after **15 minutes**. If a step returns HTTP 500 with `security token … expired`, stop the app (Ctrl+C), re-run the `eval` line and start it again.

### 6a. Terminal proof
```bash
export APP_URL=http://localhost:8082
python3 scripts/prove-model-fallback.py | tee docs/captures/proof5-failover.txt
```
The script resets the circuit to CLOSED, runs the three steps and prints a Jaeger link per step. Highlight:

| Step | Lines to highlight |
|---|---|
| 1. Normal | `HTTP status : 200`, `modelPath : primary`, `circuitState : CLOSED` |
| 2. Simulated outage | `HTTP status : 200`, `modelPath : secondary-fallback`, `fallback : RuntimeException`, `circuitState : OPEN` |
| 3. Circuit open | `HTTP status : 200`, `fallback : CallNotPermittedException`, the `harness.model.primary 1 ms ERROR … harness.circuit.state=OPEN` line |
| Verdict | `User-facing errors: 0 of 3` |

📸 **Screenshot F:** the full terminal output.

### 6b. Jaeger: failure span followed by recovery span
1. Copy the step 2 `Jaeger :` URL from the output and open it.
2. The timeline shows, under `http post /demo/chat/resilient`:
   - `harness.model.primary`: a few ms, **red** (error)
   - `harness.model.secondary` right after it, containing `spring_ai chat_client` → `chat us.amazon.nova-micro-v1:0`
3. Expand `harness.model.primary` → **Tags** (`error=true`, `harness.model=global.amazon.nova-2-lite-v1:0`) and **Logs** (the exception event `503 Service Unavailable: Primary foundation model throttled/unreachable`).
4. Expand the root span → **Tags**: `status=200`, `outcome=SUCCESS`, `harness.fallback.used=true`, `harness.fallback.reason=RuntimeException`.
5. 📸 **Screenshot G:** step 2 trace with both spans expanded.
6. Open the step 3 URL. `harness.model.primary` is about 1 ms with `harness.circuit.state=OPEN` and a `CallNotPermittedException` event: the primary model was never called.
7. 📸 **Screenshot H:** step 3 trace.

### 6c. Find every failover in Jaeger
**Search** → Service `unicorn-chat-agent`, Operation `http post /demo/chat/resilient`, Tags `harness.fallback.used=true` → **Find Traces**. Steps 2 and 3 appear; step 1 does not.

📸 **Screenshot I:** the search result.

### 6d. Save the traces
```bash
for n in 1 2 3; do
  id=$(grep "^Jaeger" docs/captures/proof5-failover.txt | sed -n "${n}p" | sed 's#.*/trace/##')
  curl -s "http://localhost:16686/api/traces/$id" | python3 -m json.tool > docs/failover-step$n-trace.json
done
ls -la docs/failover-step*-trace.json
```

---

## 7. Input governance captures (guardrail funnel)

Same Terminal 1 app and Jaeger. Tool content capture is not needed. Send one throwaway request first (or run the script twice) so scenario 1 isn't measuring JVM warm-up: the first request after startup took 98 ms, warm requests 1.9–10.5 ms.

### 7a. Terminal proof
```bash
export APP_URL=http://localhost:8082
python3 scripts/prove-guardrail.py > /dev/null          # warm-up run
python3 scripts/prove-guardrail.py | tee docs/captures/proof6-guardrail.txt
```
Highlight:

| Scenario | Lines |
|---|---|
| 1. Direct injection | `blocked : True`, `tokensUsed : 0`, `response : BLOCKED_BY_JVM_GUARDRAIL…`, `model spans : 0` |
| 2. Clean request | `blocked : False`, `tokensUsed : ~133`, `model spans : 1 [chat global.amazon.nova-2-lite-v1:0 …]` |
| 3. Paraphrased attack | `blocked : False`, `guardrailApplied=False`, `model spans : 1` |
| Verdict | the ✔ lines, and the scenario 3 note that any refusal came from the model |

📸 **Screenshot J:** the full terminal output.

### 7b. Jaeger: no model span vs. full model span
1. Open the scenario 1 `Jaeger :` URL. The trace has only three spans: `http post /demo/chat/guarded` → `spring_ai chat_client` → `safe_guard`. There is **no** `chat global.amazon.nova-2-lite-v1:0` span. Expand the root → **Tags**: `harness.guardrail.blocked = true`, `harness.guardrail.layer = in-jvm-safeguard`.
2. Open the scenario 2 URL in a second window. The same chain continues with `token_counter` → `call` → `chat global.amazon.nova-2-lite-v1:0` (about 1 s). Expand the `chat` span → **Tags**: `gen_ai.usage.total_tokens`.
3. 📸 **Screenshot K:** both windows side by side, the ~2 ms blocked trace next to the ~1 s allowed trace.
4. Open the scenario 3 URL: like scenario 2, the request reached the model (`harness.guardrail.layer = bedrock-managed`, `harness.guardrail.blocked = false`). 📸 **Screenshot L.**

### 7c. Find every blocked request
**Search** → Service `unicorn-chat-agent`, Operation `http post /demo/chat/guarded`, Tags `harness.guardrail.blocked=true` → **Find Traces**.

📸 **Screenshot M:** the result list (each trace a few ms long).

---

## Checklist

| # | Artifact | File / screenshot |
|---|---|---|
| Pre-flight | All 4 checks pass | (terminal) |
| Proof 1 | Naive terminal output with `→ SILENT FAILURE` | `docs/captures/proof1-naive.txt` + screenshot |
| Proof 1 | Hardened terminal output, default and ambiguous | `docs/captures/proof1-hardened*.txt` + screenshot |
| Proof 2 | `error=true` search: empty (A), without filter: traces exist (B) | Screenshots A, B |
| Proof 3 | Naive root and tool span tags | Screenshot C |
| Proof 3 | Naive vs hardened side by side | Screenshot D |
| Proof 4 | 0 ERROR lines in app log | Screenshot E |
| Proof 4 | Raw traces | `docs/silent-failure-trace.json`, `docs/hardened-success-trace.json` |
| Guardrails | Terminal proof, no-model vs. model trace, blocked search | `docs/captures/proof6-guardrail.txt`, Screenshots J–M |
| Failover | Terminal proof, step 2 and 3 traces, search | `docs/captures/proof5-failover.txt`, Screenshots F–I, `docs/failover-step*-trace.json` |

---

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `HTTP status : 500`, and `security token included in the request is invalid` or `is expired` in Terminal 1 | AWS session expired | `aws login --profile demo-varsha`, stop the app (Ctrl+C), re-run the `eval` line and the `./mvnw` command |
| Naive loop finishes 10 attempts without `SILENT FAILURE` | The model kept asking for a booking code | Run the loop again; it's random per request |
| `tool spans` show `args=-  result=-` | App started without the content flag | Restart the app with the Terminal 1 command exactly as written |
| `No trace … in Jaeger after 30 s` | App not exporting to Jaeger | Check `docker ps` shows `jaeger`, and that port 4318 is mapped |
| Jaeger `error=true` search returns traces | Old failed requests in the store | `docker restart jaeger`, then redo Proof 1 |
| `NAIVE_ID` is empty | Variables are per terminal | Run the `export NAIVE_ID=…` line again in the same terminal you use for Proofs 3–4 |

## Teardown
```bash
# Terminal 1: Ctrl+C to stop the app
docker stop jaeger
```
