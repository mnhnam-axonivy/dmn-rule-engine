#!/usr/bin/env bash
# Checks the two DMN engines of docker-examples with the model invoice-discount of the demo: a Gold customer gets 5 %.
#   JIT_URL=http://localhost:8090 DMN_URL=http://localhost:8091 docker-examples/smoke-test.sh
set -euo pipefail

JIT_URL="${JIT_URL:-http://localhost:8090}"
DMN_URL="${DMN_URL:-http://localhost:8091}"
MODEL="$(dirname "$0")/../rule-engine-demo/dmn/invoice-discount.dmn"
INPUT='{"customerTier":"Gold","orderAmount":1500}'
EXPECTED='"discountPercent":5'
# the first Python that runs: on Windows, python3 may be a stub of the store
for PYTHON in python3 python; do
  if "$PYTHON" -c "" > /dev/null 2>&1; then
    break
  fi
done

ready() {
  for _ in $(seq 1 60); do
    if curl -fs "$1/q/health/ready" > /dev/null; then
      return 0
    fi
    sleep 2
  done
  echo "Not ready: $1" >&2
  return 1
}

check() {
  if ! grep -q "$EXPECTED" <<< "$2"; then
    echo "$1 answered without $EXPECTED: $2" >&2
    exit 1
  fi
  echo "$1: ok"
}

ready "$JIT_URL"
ready "$DMN_URL"

# the JIT executor: the DMN file goes with every call
jit_request="$("$PYTHON" -c 'import json, sys; print(json.dumps({"model": open(sys.argv[1], encoding="utf-8").read(), "context": json.loads(sys.argv[2])}))' "$MODEL" "$INPUT")"
check "JIT executor at $JIT_URL" "$(curl -fs -X POST -H 'Content-Type: application/json' --data-binary "$jit_request" "$JIT_URL/jitdmn/dmnresult")"

# the DMN engine: it holds the model, the call names it
check "DMN engine at $DMN_URL" "$(curl -fs -X POST -H 'Content-Type: application/json' --data-binary "$INPUT" "$DMN_URL/invoice-discount/dmnresult")"

# what the connector asks to tell them apart: only the JIT executor checks a DMN file
probe='<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/" id="_probe" name="probe" namespace="urn:probe"/>'
jit_status="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/xml' --data-binary "$probe" "$JIT_URL/jitdmn/validate")"
dmn_status="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/xml' --data-binary "$probe" "$DMN_URL/jitdmn/validate")"
if [ "$jit_status" != "200" ] || [ "$dmn_status" != "404" ]; then
  echo "/jitdmn/validate: the JIT executor answered $jit_status (expected 200), the DMN engine $dmn_status (expected 404)" >&2
  exit 1
fi
echo "/jitdmn/validate tells them apart: ok"
