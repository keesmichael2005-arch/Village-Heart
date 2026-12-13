#!/usr/bin/env bash
# Self-test of scripts/simulate.sh's exit-code contract against a stubbed server (scripts/testdata/fake-sim.sh).
set -uo pipefail
cd "$(dirname "$0")/.."
T=$(mktemp -d)
trap 'rm -rf "${T:?}"' EXIT
export SIM_DIR="$T/sim" SIM_REPORT_DIR="$T/reports" SIM_GRADLE_CMD="scripts/testdata/fake-sim.sh" SIM_POLL=0.2
FAILED=0

expect() { # name, expected_code, env-assignments... -- args...
  local name=$1 want=$2; shift 2
  local envs=()
  while [ "$1" != "--" ]; do envs+=("$1"); shift; done
  shift
  env ${envs[@]+"${envs[@]}"} scripts/simulate.sh "$@" > "$T/out.txt" 2>&1
  local got=$?
  if [ "$got" -eq "$want" ]; then echo "ok   $name (exit $got)"
  else echo "FAIL $name: expected exit $want, got $got"; sed 's/^/     /' "$T/out.txt" | tail -8; FAILED=1; fi
}

expect pass            0 FAKE_CASE=pass        -- bare 5
expect fail            1 FAKE_CASE=fail        -- bare 5
expect error           2 FAKE_CASE=error       -- bare 5
expect running         2 FAKE_CASE=running     -- bare 5
expect no_clean        2 FAKE_CASE=noclean     -- bare 5
expect four_of_five    2 FAKE_CASE=fourdays    -- bare 5
expect crash_report    2 FAKE_CASE=crashreport -- bare 5
expect no_report       2 FAKE_CASE=noreport SIM_START_SECONDS=2 -- bare 5
expect crash_report_recorded 2 FAKE_CASE=crashreport -- bare 5
python3 -c 'import json,sys; r=json.load(open(sys.argv[1])); sys.exit(0 if r["clean_shutdown"] is False and r["status"]=="ERROR" and r["crash_reports"]==["crash-x.txt"] else 1)' "$SIM_REPORT_DIR/bare.json" \
  && echo "ok   crash is recorded in the report itself" || { echo "FAIL report does not record the crash"; FAILED=1; }
expect gradle_rc1      2 FAKE_CASE=rc1         -- bare 5
expect timeout         2 FAKE_CASE=sleep SIM_TIMEOUT_SECONDS=5 -- bare 5
# a child that left the process group (own session, like Gradle's daemon) is only reachable through the run token
expect escapee_killed  2 FAKE_CASE=escape SIM_TIMEOUT_SECONDS=5 -- bare 5
sleep 1
if pgrep -f "$T/sim/escapee" > /dev/null; then echo "FAIL escapee outlived its run (kill_tokened)"; pkill -f "$T/sim/escapee"; FAILED=1; else echo "ok   session-escaping child killed by the run token"; fi
if pgrep -f "$T/sim" > /dev/null; then echo "FAIL leftover fake-sim processes"; pgrep -af "$T/sim"; FAILED=1; else echo "ok   no leftover processes"; fi
expect stall           2 FAKE_CASE=sleep SIM_STALL_SECONDS=2 -- bare 5
expect slow_start      2 FAKE_CASE=slow_start SIM_START_SECONDS=2 -- bare 5
expect usage_unknown  64 -- nonesuch
expect usage_days     64 -- bare abc
expect usage_assert0  64 -- bare 0 --assert "population >= 1"
expect usage_reload   64 -- bare 5 --reload-at 5
expect usage_none     64 --
expect smoke_days0     0 FAKE_CASE=pass -- bare 0

rm -f "$SIM_DIR/fake-calls.log"
expect reload          0 FAKE_CASE=pass -- bare 4 --reload-at 2
calls=$(wc -l < "$SIM_DIR/fake-calls.log" 2>/dev/null || echo 0)
second_resume=$(python3 -c 'import json,sys; l=[json.loads(x) for x in open(sys.argv[1])]; print(len(l)==2 and l[0]["stop_after_day"]==2 and l[0]["resume"] is False and l[1]["resume"] is True and l[1]["stop_after_day"] is None)' "$SIM_DIR/fake-calls.log" 2>/dev/null)
if [ "$calls" -eq 2 ] && [ "$second_resume" = "True" ]; then echo "ok   reload makes two phases (second has resume: true)"
else echo "FAIL reload: calls=$calls second_resume=$second_resume"; FAILED=1; fi

expect reload_wrong    2 FAKE_CASE=pass FAKE_RELOAD=3 -- bare 4 --reload-at 2

# extra assertions with quotes survive into the request
rm -f "$SIM_DIR/fake-calls.log"
expect assert_escaping 0 FAKE_CASE=pass -- bare 1 --assert 'population >= "1" on day 1'
python3 -c 'import json,sys; r=json.loads(open(sys.argv[1]).readline()); sys.exit(0 if r["extra_assertions"]==["population >= \"1\" on day 1"] else 1)' "$SIM_DIR/fake-calls.log" \
  && echo "ok   --assert text reaches the request intact" || { echo "FAIL --assert text mangled"; FAILED=1; }

# --walk-log on a seeded scenario puts the log's file in the request; without it there is none
rm -f "$SIM_DIR/fake-calls.log"
expect walk_log_flag   0 FAKE_CASE=pass -- bare 1 --walk-log
expect walk_log_off    0 FAKE_CASE=pass -- bare 1
python3 -c '
import json, os, sys
l = [json.loads(x) for x in open(sys.argv[1])]
ok = l[0]["walk_log"] == os.path.realpath(sys.argv[2]) + "/bare.walk.jsonl" and "world" not in l[0] and "walk_log" not in l[1] and l[1]["scenario_file"].endswith("bare.json")
sys.exit(0 if ok else 1)' "$SIM_DIR/fake-calls.log" "$SIM_REPORT_DIR" \
  && echo "ok   --walk-log asks for the walk log, a plain run does not" || { echo "FAIL --walk-log request"; cat "$SIM_DIR/fake-calls.log"; FAILED=1; }

# --world: a saved world is copied into the run dir (never written), the request names it and asks for the walk log
W="$T/saves/My World"
mkdir -p "$W/data" "$W/region"
echo level > "$W/level.dat"; echo village > "$W/data/villageheart_village.dat"; echo lock > "$W/session.lock"; echo r > "$W/region/r.0.0.mca"
before=$(cd "$W" && find . -type f -exec sha256sum {} + | sort; find . | sort)
rm -f "$SIM_DIR/fake-calls.log"
expect world_pass      0 FAKE_CASE=pass -- --world "$W"
python3 -c '
import json, os, sys
r = json.loads(open(sys.argv[1]).readline())
ok = (r["scenario"] == "world_my_world" and r["days"] == 2 and r["world"] == os.path.realpath(sys.argv[2]) and "scenario_file" not in r
      and r["walk_log"].endswith("/world_my_world.walk.jsonl") and r["resume"] is False)
sys.exit(0 if ok else 1)' "$SIM_DIR/fake-calls.log" "$W" \
  && echo "ok   --world request: name, 2 days by default, the world, the walk log" || { echo "FAIL --world request"; cat "$SIM_DIR/fake-calls.log"; FAILED=1; }
[ -f "$SIM_REPORT_DIR/world_my_world.json" ] && echo "ok   --world report is world_<folder>.json" || { echo "FAIL --world report name"; ls "$SIM_REPORT_DIR"; FAILED=1; }
if [ -f "$SIM_DIR/world/level.dat" ] && [ -f "$SIM_DIR/world/region/r.0.0.mca" ] && [ ! -e "$SIM_DIR/world/session.lock" ]; then echo "ok   the world is copied into the run dir (without its session.lock)"
else echo "FAIL world copy"; find "$SIM_DIR/world" 2>&1 | head; FAILED=1; fi
echo changed > "$SIM_DIR/world/level.dat"   # the server writes the copy...
after=$(cd "$W" && find . -type f -exec sha256sum {} + | sort; find . | sort)
[ "$before" = "$after" ] && echo "ok   the original world is untouched" || { echo "FAIL the original world changed"; FAILED=1; }
rm -f "$SIM_DIR/fake-calls.log"
expect world_days      0 FAKE_CASE=pass -- --world "$W" 3 --assert "population >= 1"
python3 -c 'import json,sys; r=json.loads(open(sys.argv[1]).readline()); sys.exit(0 if r["days"]==3 and r["extra_assertions"]==["population >= 1"] else 1)' "$SIM_DIR/fake-calls.log" \
  && echo "ok   --world days and --assert reach the request" || { echo "FAIL --world days"; FAILED=1; }
[ "$(cat "$SIM_DIR/world/level.dat")" = "level" ] && echo "ok   a new --world run starts from a fresh copy" || { echo "FAIL the old copy was reused"; FAILED=1; }
expect world_fail      1 FAKE_CASE=fail -- --world "$W" 1
expect world_crash     2 FAKE_CASE=crashreport -- --world "$W" 1
mkdir -p "$T/notaworld" "$T/novillage"; echo l > "$T/novillage/level.dat"
expect usage_world_none      64 -- --world
expect usage_world_missing   64 -- --world "$T/nonesuch"
expect usage_world_nolevel   64 -- --world "$T/notaworld"
expect usage_world_novillage 64 -- --world "$T/novillage"
expect usage_world_reload    64 -- --world "$W" 4 --reload-at 2
expect usage_world_days      64 -- --world "$W" abc
mkdir -p "$SIM_DIR/inside/data"; echo l > "$SIM_DIR/inside/level.dat"; echo v > "$SIM_DIR/inside/data/villageheart_village.dat"
expect usage_world_in_rundir 64 -- --world "$SIM_DIR/inside"
[ -f "$SIM_DIR/inside/level.dat" ] && echo "ok   a refused world in the run dir is left alone" || { echo "FAIL the refused world was touched"; FAILED=1; }
expect usage_rundir_in_world 64 SIM_DIR="$W/run" -- --world "$W"
[ ! -e "$W/run" ] && echo "ok   no run dir was made inside the world" || { echo "FAIL a run dir was made inside the world"; FAILED=1; }

# the lock refuses a second simulation
mkdir -p "$SIM_DIR"
locked=$( exec 8> "$SIM_DIR/.lock"; flock -n 8; FAKE_CASE=pass scripts/simulate.sh bare 5 > /dev/null 2>&1; echo $? )
if [ "$locked" -eq 2 ]; then echo "ok   lock held (exit 2)"; else echo "FAIL lock held: expected 2, got $locked"; FAILED=1; fi

# isolation: a bystander run (own dirs, own token) must survive another run finishing and another being killed
SIM_DIR="$T/simA" SIM_REPORT_DIR="$T/repA" FAKE_CASE=sleep SIM_TIMEOUT_SECONDS=60 SIM_STALL_SECONDS=60 scripts/simulate.sh bare 5 > "$T/outA.txt" 2>&1 &
A=$!
sleep 3
expect isolation_other_finishes 0 SIM_DIR="$T/simB" SIM_REPORT_DIR="$T/repB" FAKE_CASE=pass -- bare 5
expect isolation_other_times_out 2 SIM_DIR="$T/simC" SIM_REPORT_DIR="$T/repC" FAKE_CASE=sleep SIM_TIMEOUT_SECONDS=4 -- bare 5
if kill -0 "$A" 2>/dev/null && pgrep -f "$T/simA" > /dev/null; then echo "ok   concurrent run A survived B finishing and C being killed"
else echo "FAIL concurrent run A was killed by another run"; FAILED=1; fi
kill -TERM "$A" 2>/dev/null; wait "$A" 2>/dev/null
sleep 1.5
if pgrep -f "$T/simA" > /dev/null; then echo "FAIL run A left processes behind after SIGTERM"; FAILED=1; else echo "ok   run A cleaned up after itself"; fi
exit $FAILED
