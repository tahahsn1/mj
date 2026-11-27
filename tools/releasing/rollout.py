from __future__ import annotations

import json
import subprocess
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from releasing import play, project
from releasing.project import Version
from releasing.stores import GITLAB_PROJECT_ID

FULL_ROLLOUT_AFTER = timedelta(days=3)
CRASH_RATE_LIMIT = 0.0109
ANR_RATE_LIMIT = 0.0047
WORSE_THAN_PREVIOUS = 2.0
VITALS_TIME_ZONE = "America/Los_Angeles"


@dataclass(frozen=True)
class Rate:
    rate: float | None
    users: int


@dataclass(frozen=True)
class Decision:
    promote: bool
    reasons: list[str]


def released_at(version: Version) -> datetime:
    result = subprocess.run(["glab", "api", f"projects/{GITLAB_PROJECT_ID}/releases/{version.tag}"],
                            capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError(f"no GitLab release {version.tag}, run release.py publish first")
    return datetime.fromisoformat(json.loads(result.stdout)["released_at"].replace("Z", "+00:00"))


def day(value: date) -> dict:
    return {"year": value.year, "month": value.month, "day": value.day, "timeZone": {"id": VITALS_TIME_ZONE}}


def latest_daily_end(session: play.Session, metric_set: str) -> date:
    freshness = play.reporting_freshness(session, metric_set)
    end = play.daily_end(freshness)
    if end is None:
        raise RuntimeError(play.describe_freshness(metric_set, freshness))
    return end


def weighted_rates(rows: list[dict], metric: str) -> dict[int, Rate]:
    totals: dict[int, list[float]] = {}
    for row in rows:
        code = next((int(item["stringValue"]) for item in row.get("dimensions", [])
                     if item.get("dimension") == "versionCode"), None)
        values = {item["metric"]: float(item.get("decimalValue", {}).get("value", "nan"))
                  for item in row.get("metrics", [])}
        users = values.get("distinctUsers", 0.0)
        rate = values.get(metric)
        if code is None or rate is None or rate != rate or users <= 0:
            continue
        total = totals.setdefault(code, [0.0, 0.0])
        total[0] += rate * users
        total[1] += users
    return {code: Rate(weighted / users if users else None, int(users)) for code, (weighted, users) in totals.items()}


def combined(rates: dict[int, Rate], codes: set[int]) -> Rate:
    chosen = [rates[code] for code in codes if code in rates and rates[code].rate is not None]
    users = sum(rate.users for rate in chosen)
    if not users:
        return Rate(None, 0)
    return Rate(sum(rate.rate * rate.users for rate in chosen) / users, users)


def query(session: play.Session, metric_set: str, metric: str, start: date, end: date) -> dict[int, Rate]:
    body = {"timelineSpec": {"aggregationPeriod": "DAILY", "startTime": day(start), "endTime": day(end)},
            "dimensions": ["versionCode"], "metrics": [metric, "distinctUsers"], "pageSize": 10000}
    rows = []
    while True:
        response = session.call("POST", f"{play.REPORTING}/{metric_set}:query", f"querying Play vitals {metric}",
                                json=body)
        rows += response.get("rows", [])
        token = response.get("nextPageToken")
        if not token:
            return weighted_rates(rows, metric)
        body["pageToken"] = token


def version_codes(code: int) -> set[int]:
    return {project.abi_version_code(code, abi) for abi in project.ABI_OFFSETS} | {code}


def decide(name: str, new: Rate, previous: Rate, limit: float) -> list[str]:
    if new.rate is None:
        return [f"no {name} data for the new version yet"]
    reasons = []
    if new.rate >= limit:
        reasons.append(f"{name} {new.rate:.2%} over {new.users} users is at or above Play's {limit:.2%} limit")
    if previous.rate and new.rate > previous.rate * WORSE_THAN_PREVIOUS:
        reasons.append(f"{name} {new.rate:.2%} is more than {WORSE_THAN_PREVIOUS:g} times the previous "
                       f"version's {previous.rate:.2%}")
    return reasons


def evaluate(version: Version, session: play.Session, now: datetime) -> tuple[Decision, list[str]]:
    started = released_at(version)
    lines = [f"Rollout of {version.name} started {started:%Y-%m-%d %H:%M} UTC"]
    reasons = []
    if now - started < FULL_ROLLOUT_AFTER:
        reasons.append(f"only {(now - started).days} of {FULL_ROLLOUT_AFTER.days} days have passed")
    new_codes = version_codes(version.code)
    previous_codes = version_codes(version.code - 1)
    for metric_set, metric, limit, name in (
            ("crashRateMetricSet", "userPerceivedCrashRate", CRASH_RATE_LIMIT, "user perceived crash rate"),
            ("anrRateMetricSet", "userPerceivedAnrRate", ANR_RATE_LIMIT, "user perceived ANR rate")):
        end = latest_daily_end(session, metric_set)
        start = started.date()
        if end < start:
            reasons.append(f"Play vitals {name} data ends {end}, before the rollout started")
            continue
        rates = query(session, metric_set, metric, start, end)
        new, previous = combined(rates, new_codes), combined(rates, previous_codes)
        lines.append(f"{name} {start} to {end}: new {shown(new)}, previous {shown(previous)}")
        reasons += decide(name, new, previous, limit)
    return Decision(promote=not reasons, reasons=reasons), lines


def production_release(edit: play.Edit, version: Version) -> tuple[dict, dict | None]:
    track = edit.track("production")
    name = play.release_name(version.name, version.code)
    release = next((release for release in track.get("releases", []) if release.get("name") == name), None)
    return track, release


def shown(rate: Rate) -> str:
    return "no data" if rate.rate is None else f"{rate.rate:.3%} over {rate.users} users"


def rollout(key_path: Path, apply: bool, now: datetime | None = None) -> tuple[bool, list[str]]:
    version = project.current_version()
    session = play.session(key_path)
    with play.Edit(session) as edit:
        track, release = production_release(edit, version)
        if release is None:
            raise RuntimeError(f"Play production has no {version.name} release, run release.py publish first")
        if release.get("status") == "completed":
            return True, [f"Play production already serves {version.name} to everyone"]
        if release.get("status") == "halted":
            return False, [f"the {version.name} rollout is halted, it is resumed only by hand"]
        decision, lines = evaluate(version, session, now or datetime.now(timezone.utc))
        if not decision.promote:
            return False, lines + [f"holding at {release.get('userFraction', 0):.0%}: {reason}"
                                   for reason in decision.reasons]
        if not apply:
            return True, lines + ["ready for 100%, run with --apply to roll out to everyone"]
        completed = {key: value for key, value in release.items() if key != "userFraction"}
        completed["status"] = "completed"
        edit.set_track("production", play.track_releases(track, completed))
        edit.commit()
    return True, lines + [f"Play production now serves {version.name} to everyone"]


def halt(key_path: Path) -> list[str]:
    version = project.current_version()
    session = play.session(key_path)
    with play.Edit(session) as edit:
        track, release = production_release(edit, version)
        if release is None or release.get("status") != "inProgress":
            raise RuntimeError(f"Play production has no {version.name} rollout in progress to halt")
        edit.set_track("production", play.track_releases(track, {**release, "status": "halted"}))
        edit.commit()
    return [f"halted the {version.name} rollout at {release.get('userFraction', 0):.0%}"]
