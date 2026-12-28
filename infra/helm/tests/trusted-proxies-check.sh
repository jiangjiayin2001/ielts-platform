#!/bin/sh
# T100 render matrix: businessApi.trustedProxies must never be silently defaulted outside local environments.
# Runs with any helm 3.x binary (CI uses alpine/helm:3.16.3 inside docker).
set -eu

CHART=${CHART:-infra/helm/ielts-platform}
RELEASE=t100-check
failures=0
checks=0

pass() { checks=$((checks + 1)); printf "ok   %s\n" "$1"; }
fail() { failures=$((failures + 1)); printf "FAIL %s\n" "$1"; }

render() { helm template "$RELEASE" "$CHART" "$@"; }

if helm lint "$CHART" >/dev/null 2>&1; then
  pass "helm lint (development defaults)"
else
  fail "helm lint (development defaults)"
fi

# 1) development without trustedProxies -> Kind default
if out=$(render 2>/dev/null) && printf "%s" "$out" | grep -q 'value: "10.244.0.0/16"'; then
  pass "development + unset -> 10.244.0.0/16"
else
  fail "development + unset -> 10.244.0.0/16"
fi

# 2) production with an explicit CIDR -> renders exactly that value
if out=$(render --set config.appEnv=production --set businessApi.trustedProxies=172.20.0.0/16 2>/dev/null) \
   && printf "%s" "$out" | grep -q 'value: "172.20.0.0/16"'; then
  pass "production + explicit -> 172.20.0.0/16"
else
  fail "production + explicit -> 172.20.0.0/16"
fi

# 3) production/staging without trustedProxies -> rendering must fail with a clear message
for env in production staging; do
  if render --set config.appEnv=$env >/dev/null 2>err.txt; then
    fail "$env + unset -> must fail, but rendered"
  elif grep -q "businessApi.trustedProxies must be set explicitly" err.txt; then
    pass "$env + unset -> fails with explicit message"
  else
    fail "$env + unset -> failed without the expected message"
    cat err.txt >&2
  fi
done
rm -f err.txt

printf "\n%d checks, %d failure(s)\n" "$checks" "$failures"
[ "$failures" -eq 0 ]
