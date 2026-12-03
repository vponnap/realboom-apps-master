#!/usr/bin/env bash
# Creates test users through the UAM APIs and adds them to an organization, so the org builder
# (Org builder -> add person) and the Roles & logins flow can be tried with a realistic headcount.
#
#   ADMIN_USER=superadmin ADMIN_PASSWORD='...' ./scripts/seed_org_test_users.sh
#
# Settings (environment variables):
#   UAM_URL         UAM base URL through the gateway   (default https://rider.thebridaldesire.com/api/v1/uam)
#   ADMIN_USER      a user allowed to create users and add organization members (SUPER_ADMIN works)
#   ADMIN_PASSWORD  that user's password
#   ORG_CODE        organization the users are added to as members   (default DEFAULT)
#   COUNT           how many users to create                          (default 100)
#   PREFIX          user name prefix: <PREFIX>001 .. <PREFIX>NNN     (default orgtest)
#   USER_PASSWORD   password given to every test user                 (default 'Test@12345!')
#   OUT_FILE        CSV of what was created                           (default ./org_test_users.csv)
#   PAUSE           seconds to wait between users (rate limit)        (default 0.2)
#
# Needs curl and python (python only reads the JSON answers). Safe to run again: users that already
# exist are looked up by phone number and just (re)added to the organization.
# Every user is named "<PREFIX>NNN" with phone 9000000NNN and email <PREFIX>NNN@example.com, so they are
# easy to find and to delete later. Run it against a test environment, not production.

set -u

UAM_URL="${UAM_URL:-https://rider.thebridaldesire.com/api/v1/uam}"
ADMIN_USER="${ADMIN_USER:?set ADMIN_USER}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:?set ADMIN_PASSWORD}"
ORG_CODE="${ORG_CODE:-DEFAULT}"
COUNT="${COUNT:-100}"
PREFIX="${PREFIX:-orgtest}"
USER_PASSWORD="${USER_PASSWORD:-Test@12345!}"
OUT_FILE="${OUT_FILE:-./org_test_users.csv}"

PY="$(command -v python3 || command -v python)"
[ -n "$PY" ] || { echo "python is needed to read JSON answers" >&2; exit 1; }

# json_get '<json>' 'a.b.0.c'  -> value (empty when missing)
json_get() {
  "$PY" -c '
import json, sys
try:
    node = json.loads(sys.argv[1])
    for part in sys.argv[2].split("."):
        node = node[int(part)] if isinstance(node, list) else node.get(part)
        if node is None:
            break
    print("" if node is None else node)
except Exception:
    print("")
' "$1" "$2"
}

echo "Signing in as $ADMIN_USER ..."
LOGIN=$(curl -sS -X POST "$UAM_URL/identity/auth/login" -H 'Content-Type: application/json' \
  -d "{\"requestObject\":{\"username\":\"$ADMIN_USER\",\"password\":\"$ADMIN_PASSWORD\"}}")
TOKEN=$(json_get "$LOGIN" responseObject.accessToken)
[ -n "$TOKEN" ] || { echo "Login failed: $LOGIN" >&2; exit 1; }
AUTH=(-H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json')

echo "Finding organization $ORG_CODE ..."
ORGS=$(curl -sS "${AUTH[@]}" "$UAM_URL/organizations?page=0&size=200")
ORG_ID=$("$PY" -c '
import json, sys
code = sys.argv[2].lower()
try:
    for org in json.loads(sys.argv[1])["responseObject"]["content"]:
        if str(org.get("code", "")).lower() == code or str(org.get("id", "")).lower() == code:
            print(org["id"])
            break
except Exception:
    pass
' "$ORGS" "$ORG_CODE")
[ -n "$ORG_ID" ] || { echo "Organization '$ORG_CODE' not found: $ORGS" >&2; exit 1; }
echo "Organization id: $ORG_ID"

echo "username,password,userId,userStatus,memberStatus" > "$OUT_FILE"
created=0; existed=0; failed=0; added=0

for i in $(seq 1 "$COUNT"); do
  n=$(printf '%03d' "$i")
  username="$PREFIX$n"
  phone="9000000$(printf '%03d' "$i")"
  body="{\"requestObject\":{\"username\":\"$username\",\"password\":\"$USER_PASSWORD\",\"fullName\":\"Test User $n\",\"userType\":\"OPS\",\"email\":\"$username@example.com\",\"phoneNumber\":\"$phone\",\"roles\":[],\"status\":\"ACTIVE\"}}"

  resp=$(curl -sS -w '\n%{http_code}' -X POST "${AUTH[@]}" "$UAM_URL/users" -d "$body")
  code="${resp##*$'\n'}"; json="${resp%$'\n'*}"
  user_status="created"
  if [ "$code" = "201" ] || [ "$code" = "200" ]; then
    user_id=$(json_get "$json" responseObject.id)
    created=$((created + 1))
  elif [ "$code" = "409" ]; then
    # already there: look the account up by its phone number
    found=$(curl -sS "${AUTH[@]}" "$UAM_URL/users/by-phone/$phone")
    user_id=$(json_get "$found" responseObject.id)
    user_status="existed"
    existed=$((existed + 1))
  else
    echo "  $username: user not created (HTTP $code) $json" >&2
    echo "$username,,,failed,-" >> "$OUT_FILE"
    failed=$((failed + 1))
    continue
  fi
  if [ -z "$user_id" ]; then
    echo "  $username: no user id in the answer" >&2
    echo "$username,,,failed,-" >> "$OUT_FILE"
    failed=$((failed + 1))
    continue
  fi

  m=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "${AUTH[@]}" "$UAM_URL/organizations/$ORG_ID/members" \
        -d "{\"requestObject\":{\"userId\":\"$user_id\"}}")
  if [ "$m" = "201" ] || [ "$m" = "200" ]; then
    member_status="member"; added=$((added + 1))
  else
    member_status="not-added(HTTP $m)"
  fi
  echo "$username,$USER_PASSWORD,$user_id,$user_status,$member_status" >> "$OUT_FILE"
  [ $((i % 10)) -eq 0 ] && echo "  $i / $COUNT done"
  sleep "${PAUSE:-0.2}"   # stay under the gateway's rate limit
done

echo
echo "Created: $created  already existed: $existed  failed: $failed  added to $ORG_CODE: $added"
echo "Details: $OUT_FILE"
