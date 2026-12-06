#!/usr/bin/env python3

import argparse
import io
import re
import statistics
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image, ImageChops

PACKAGE = "com.gitlab.mudlej.MjPdfReader"
READER = f"{PACKAGE}/.ui.reader.MainActivity"
HIGHLIGHTS = f"{PACKAGE}/.ui.userhighlights.UserHighlightsActivity"
NOTES = f"{PACKAGE}/.ui.usernotes.UserNotesActivity"
TEXT_MODE = f"{PACKAGE}/.ui.text_mode.TextModeActivity"
FIXTURES = Path(__file__).resolve().parents[1] / "fixtures" / "out"
DEVICE_DIRECTORY = "/sdcard/Download/perf-compare"
LIST_DOCUMENT = "perf-book-highlights.pdf"
TEXT_DOCUMENT = "perf-500p.pdf"
HIGHLIGHT_DOCUMENT = "highlights_mj_authored.pdf"
DOCUMENTS = (LIST_DOCUMENT, TEXT_DOCUMENT, HIGHLIGHT_DOCUMENT)
CARD = "textSelectionActionCard"
LIST_TIMEOUT_SECONDS = 180
ACTION_TIMEOUT_SECONDS = 15
SLOW_FRAME_MS = 25.0
FRAME_BURST_MS = 200
SETTLE_SECONDS = 10
DRAG_ATTEMPTS = 3
LONG_PRESS_HOLD_MS = 900
NOW = "$(( $(cut -d ' ' -f1 /proc/uptime | tr -d .) * 10 ))"
HIGHLIGHT_YELLOW = (255, 241, 118)
COLOUR_TOLERANCE = 18
MENU_ID = f"{PACKAGE}:id/readerActionsOption"
MENU_LABELS = re.compile(r"^(Actions|More options)$", re.IGNORECASE)


class NotAvailable(Exception):
    pass


class Device:
    def __init__(self, serial):
        self.serial = serial

    def adb(self, *arguments, binary=False, check=True):
        result = subprocess.run(["adb", "-s", self.serial, *arguments], capture_output=True)
        if check and result.returncode != 0:
            raise RuntimeError(f"adb {' '.join(arguments)} failed: {result.stderr.decode(errors='replace').strip()}")
        return result.stdout if binary else result.stdout.decode(errors="replace")

    def shell(self, *arguments, check=True):
        return self.adb("shell", *arguments, check=check)

    def screenshot(self):
        return Image.open(io.BytesIO(self.adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")

    def size(self):
        width, height = re.search(r"(\d+)x(\d+)", self.shell("wm", "size")).groups()
        return int(width), int(height)

    def timed(self, start, condition, timeout=ACTION_TIMEOUT_SECONDS):
        values = self.stopwatch([start, wait_for(condition, timeout, "t0"), since("t0")])
        return values[0] if values else None

    def stopwatch(self, steps):
        script = "\n".join([
            f"t0={NOW}",
            *steps,
        ])
        lines = self.shell(script).strip().splitlines()
        if not lines or lines[-1] == "timeout":
            return None
        return [float(value) for value in lines]

    def ui_nodes(self):
        self.shell("uiautomator", "dump", "/sdcard/perf-compare-ui.xml", check=False)
        dump = self.shell("cat", "/sdcard/perf-compare-ui.xml", check=False)
        self.shell("rm", "-f", "/sdcard/perf-compare-ui.xml", check=False)
        return re.findall(r"<node [^>]*>", dump)


def attribute(node, name):
    found = re.search(name + r'="([^"]*)"', node)
    return found.group(1) if found else ""


def centre(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", attribute(node, "bounds")))
    return (left + right) // 2, (top + bottom) // 2


def elapsed(start):
    return f"$(( {NOW} - ${start} ))"


def since(start):
    return f"echo {elapsed(start)}"


def wait_for(condition, timeout, start):
    return ("while ! { " + condition + "; }; do "
            f"if [ {elapsed(start)} -gt {int(timeout * 1000)} ]; then echo timeout; exit 0; fi; done")


def section(activity):
    name = activity.rsplit(".", 1)[1]
    return f"dumpsys activity top | sed -n '/ACTIVITY .*{name}/,/ACTIVITY /p'"


def shows(view_id):
    return "[0-9a-f]+ V[^}]*app:id/" + view_id + r"\}"


def drawn(view_id):
    return r"[0-9a-f]+ V[^ ]* [^ ]{6}\.\. [0-9]+,[0-9]+-[0-9]+,[0-9]+ [^}]*app:id/" + view_id + r"\}"


def visible_condition(activity, view_id):
    return f"{section(activity)} | grep -qE '{drawn(view_id)}'"


def list_done_condition(activity):
    return (f"d=$({section(activity)}); echo \"$d\" | grep -q 'app:id/primaryText}}' && "
            f"! echo \"$d\" | grep -qE '{shows('(scanProgressBar|progressBar)')}'")


def text_mode_done_condition():
    return (f"d=$({section(TEXT_MODE)}); echo \"$d\" | grep -qE '{drawn('pageText')}' && "
            f"! echo \"$d\" | grep -qE '{shows('(progressBar|pageProgressBar)')}'")


def focus(device):
    found = re.search(r"mCurrentFocus=(\S+ \S+ \S+)", device.shell("dumpsys", "window", "displays"))
    return found.group(1) if found else ""


def install(device, apk):
    device.adb("uninstall", PACKAGE, check=False)
    device.adb("install", "-g", str(apk))
    device.shell("appops", "set", "--uid", PACKAGE, "MANAGE_EXTERNAL_STORAGE", "allow")
    version = re.search(r"versionName=(\S+)", device.shell("dumpsys", "package", PACKAGE))
    return version.group(1) if version else "unknown"


def push_fixtures(device):
    device.shell("mkdir", "-p", DEVICE_DIRECTORY)
    for name in DOCUMENTS:
        source = FIXTURES / name
        if not source.is_file():
            raise RuntimeError(f"{source} is missing, run just generate-test-pdfs")
        device.adb("push", str(source), f"{DEVICE_DIRECTORY}/{name}")


def file_uri(document):
    return f"file://{DEVICE_DIRECTORY}/{document}"


def open_reader(device, document):
    device.shell("am", "force-stop", PACKAGE)
    device.shell("am", "start", "-W", "-n", READER, "-a", "android.intent.action.VIEW",
                 "-d", file_uri(document), "-t", "application/pdf")
    if device.timed("true", visible_condition(READER, "pdfView"), 30) is None:
        raise RuntimeError(f"the reader never showed {document}")
    time.sleep(2.5)


def time_list_open(device, activity):
    start = (f"am start -n {activity} --es filePathKey {file_uri(LIST_DOCUMENT)} "
             f"--es name {LIST_DOCUMENT} >/dev/null")
    elapsed = device.timed(start, list_done_condition(activity), LIST_TIMEOUT_SECONDS)
    if elapsed is None:
        raise RuntimeError(f"{activity} never finished listing {LIST_DOCUMENT}")
    return elapsed


def close_activity(device):
    device.shell("input", "keyevent", "BACK")
    time.sleep(1.0)


def measure_lists(device):
    samples = {}
    open_reader(device, LIST_DOCUMENT)
    samples["highlights_first_open"] = time_list_open(device, HIGHLIGHTS)
    close_activity(device)
    samples["notes_after_highlights"] = time_list_open(device, NOTES)
    close_activity(device)
    samples["highlights_again"] = time_list_open(device, HIGHLIGHTS)
    close_activity(device)
    open_reader(device, LIST_DOCUMENT)
    samples["notes_first_open"] = time_list_open(device, NOTES)
    close_activity(device)
    return samples


def end_handle(before, after, press_y):
    band = (0, max(0, press_y - 120), before.width, min(before.height, press_y + 260))
    difference = ImageChops.difference(before.crop(band), after.crop(band)).convert("L").point(
        lambda value: 255 if value > 24 else 0)
    box = difference.getbbox()
    if box is None:
        return None
    bottom = box[3]
    strip = difference.crop((0, max(0, bottom - 24), difference.width, bottom))
    columns = [x for x in range(strip.width) if strip.crop((x, 0, x + 1, strip.height)).getbbox()]
    if not columns:
        return None
    start = columns[-1]
    for left, right in zip(reversed(columns[:-1]), reversed(columns[1:])):
        if right - left > 6:
            break
        start = left
    return (start + columns[-1]) // 2, band[1] + bottom - 14


def dismiss_selection(device):
    width, height = device.size()
    device.shell("input", "tap", str(width // 2), str(int(height * 0.2)))
    time.sleep(0.5)


def select_word(device):
    width, height = device.size()
    for step in range(6):
        press_x, press_y = width // 2, int(height * 0.42) + step * 23
        before = device.screenshot()
        device.shell("input", "swipe", str(press_x), str(press_y), str(press_x), str(press_y), "900")
        time.sleep(1.2)
        handle = end_handle(before, device.screenshot(), press_y)
        if handle is not None:
            return (press_x, press_y), handle
        dismiss_selection(device)
    raise NotAvailable("no long press selected a word, so there is no handle to drag")


def frame_durations(device):
    durations = []
    columns = None
    for line in device.shell("dumpsys", "gfxinfo", PACKAGE, "framestats").splitlines():
        fields = line.strip().rstrip(",").split(",")
        if fields[0] == "Flags":
            columns = {name: index for index, name in enumerate(fields)}
        elif columns and len(fields) >= len(columns) and fields[0] == "0":
            completed = int(fields[columns["FrameCompleted"]])
            intended = int(fields[columns["IntendedVsync"]])
            if completed > intended:
                durations.append((completed - intended) / 1e6)
        elif not line.strip():
            columns = None
    return durations


def frame_times(device):
    times = set()
    columns = None
    for line in device.shell("dumpsys", "gfxinfo", PACKAGE, "framestats").splitlines():
        fields = line.strip().rstrip(",").split(",")
        if fields[0] == "Flags":
            columns = {name: index for index, name in enumerate(fields)}
        elif columns and len(fields) >= len(columns) and fields[0].isdigit():
            times.add((int(fields[columns["IntendedVsync"]]), int(fields[columns["FrameCompleted"]])))
        elif not line.strip():
            columns = None
    return sorted(time for time in times if time[1] > time[0])


def burst_span(times):
    if not times:
        return None
    start = times[0][0]
    burst = [completed for intended, completed in times if intended - start < FRAME_BURST_MS * 1e6]
    return (max(burst) - start) / 1e6


def percentile(values, fraction):
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, int(len(ordered) * fraction))]


def drag_once(device):
    open_reader(device, TEXT_DOCUMENT)
    _, (x, y) = select_word(device)
    width, height = device.size()
    page_band = (0, int(height * 0.15), width, max(int(height * 0.15) + 40, y - 300))
    device.shell("dumpsys", "gfxinfo", PACKAGE, "reset")
    before = device.screenshot().crop(page_band)
    device.shell("input", "swipe", str(x), str(y), str(x + 330), str(y + 170), "1200")
    time.sleep(0.5)
    frames = frame_durations(device)
    panned = ImageChops.difference(before, device.screenshot().crop(page_band)).getbbox() is not None
    if len(frames) < 20 or panned:
        return None, f"the swipe drew {len(frames)} frames and {'moved' if panned else 'kept'} the page"
    return frames, None


def measure_drag(device):
    reasons = []
    for _ in range(DRAG_ATTEMPTS):
        frames, reason = drag_once(device)
        if frames is not None:
            return {
                "drag_frame_p50": percentile(frames, 0.50),
                "drag_frame_p90": percentile(frames, 0.90),
                "drag_frame_p99": percentile(frames, 0.99),
                "drag_slow_frames_percent": 100.0 * sum(1 for value in frames if value > SLOW_FRAME_MS) / len(frames),
            }
        reasons.append(reason)
    raise RuntimeError(f"{DRAG_ATTEMPTS} swipes did not drag the selection handle: " + "; ".join(reasons))


class Probe:
    def __init__(self):
        self.press = None
        self.highlight = None
        self.menu = None


def measure_long_press(device, probe):
    open_reader(device, TEXT_DOCUMENT)
    if probe.press is None:
        probe.press, _ = select_word(device)
        open_reader(device, TEXT_DOCUMENT)
    x, y = probe.press
    shown = f"{section(READER)} | grep -qE '{shows(CARD)}'"
    values = device.stopwatch([
        f"input motionevent DOWN {x} {y}",
        wait_for(shown, ACTION_TIMEOUT_SECONDS, "t0"),
        since("t0"),
        f"while [ {elapsed('t0')} -lt {LONG_PRESS_HOLD_MS} ]; do :; done",
        f"input motionevent UP {x} {y}",
        f"t1={NOW}",
        wait_for(visible_condition(READER, CARD), ACTION_TIMEOUT_SECONDS, "t1"),
        since("t1"),
    ])
    if values is None:
        device.shell("input", "motionevent", "UP", str(x), str(y), check=False)
        raise NotAvailable("a long press on a word never showed and drew the selection card")
    time.sleep(1.0)
    return {"long_press_card": values[0], "release_card_drawn": values[1]}


def find_highlight(image):
    rows = {}
    for y in range(0, image.height, 3):
        for x in range(0, image.width, 3):
            pixel = image.getpixel((x, y))
            if all(abs(pixel[i] - HIGHLIGHT_YELLOW[i]) <= COLOUR_TOLERANCE for i in range(3)):
                rows.setdefault(y, []).append(x)
    if not rows:
        return None
    band = max(rows.items(), key=lambda item: len(item[1]))
    if len(band[1]) < 20:
        return None
    return statistics.median(band[1]), band[0]


def measure_highlight_tap(device, probe):
    open_reader(device, HIGHLIGHT_DOCUMENT)
    if probe.highlight is None:
        found = find_highlight(device.screenshot())
        if found is None:
            raise NotAvailable(f"no yellow highlight is drawn on the first screen of {HIGHLIGHT_DOCUMENT}")
        probe.highlight = (int(found[0]), int(found[1]))
    x, y = probe.highlight
    elapsed = device.timed(f"input tap {x} {y}", visible_condition(READER, CARD))
    if elapsed is None:
        raise NotAvailable("tapping a highlight never showed the highlight card")
    time.sleep(1.0)
    dismiss_selection(device)
    device.shell("dumpsys", "gfxinfo", PACKAGE, "reset")
    device.shell("input", "tap", str(x), str(y))
    time.sleep(1.0)
    frames = burst_span(frame_times(device))
    if frames is None:
        raise NotAvailable("tapping a highlight drew no frame")
    return {"highlight_tap_card": elapsed, "highlight_tap_frames": frames}


def measure_highlight_scroll(device):
    open_reader(device, HIGHLIGHT_DOCUMENT)
    width, height = device.size()
    up = ("input", "swipe", str(width // 2), str(int(height * 0.55)), str(width // 2), str(int(height * 0.45)), "1200")
    back = ("input", "swipe", str(width // 2), str(int(height * 0.45)), str(width // 2), str(int(height * 0.55)), "300")
    device.shell(*up)
    device.shell(*back)
    time.sleep(1.0)
    device.shell("dumpsys", "gfxinfo", PACKAGE, "reset")
    device.shell(*up)
    time.sleep(0.5)
    frames = frame_durations(device)
    if len(frames) < 10:
        raise NotAvailable(f"scrolling the highlighted page drew {len(frames)} frames")
    return {
        "highlight_scroll_p50": percentile(frames, 0.50),
        "highlight_scroll_p90": percentile(frames, 0.90),
    }


def find_menu_button(device):
    for node in device.ui_nodes():
        if attribute(node, "package") != PACKAGE:
            continue
        if attribute(node, "resource-id") == MENU_ID or MENU_LABELS.match(attribute(node, "content-desc")):
            return centre(node)
    return None


def measure_menu(device, probe):
    open_reader(device, TEXT_DOCUMENT)
    if probe.menu is None:
        probe.menu = find_menu_button(device)
        if probe.menu is None:
            raise NotAvailable("the reader shows no Actions or More options button")
    x, y = probe.menu
    before = focus(device)
    unchanged = f"dumpsys window displays | grep -q 'mCurrentFocus={before}'"
    elapsed = device.timed(f"input tap {x} {y}", f"! {unchanged}")
    if elapsed is None:
        raise NotAvailable("tapping the menu button never moved focus to a menu window")
    time.sleep(1.0)
    device.shell("input", "keyevent", "BACK")
    time.sleep(0.5)
    return {"menu_open": elapsed}


def measure_text_mode(device, probe):
    open_reader(device, TEXT_DOCUMENT)
    start = (f"am start -n {TEXT_MODE} --es filePathKey {file_uri(TEXT_DOCUMENT)} "
             "--ei pageNumber 0 >/dev/null")
    elapsed = device.timed(start, text_mode_done_condition(), 30)
    if elapsed is None:
        raise NotAvailable("Text Mode never showed the text of the first page")
    close_activity(device)
    return {"text_mode_enter": elapsed}


ACTIONS = [
    ("lists", lambda device, probe: measure_lists(device)),
    ("drag", lambda device, probe: measure_drag(device)),
    ("long-press", measure_long_press),
    ("highlight-tap", measure_highlight_tap),
    ("highlight-scroll", lambda device, probe: measure_highlight_scroll(device)),
    ("menu", measure_menu),
    ("text-mode", measure_text_mode),
]

METRICS = [
    ("highlights_first_open", "My Highlights, first open", "ms", 30.0),
    ("notes_first_open", "My Notes, first open", "ms", 30.0),
    ("notes_after_highlights", "My Notes, after My Highlights", "ms", 30.0),
    ("highlights_again", "My Highlights, opened again", "ms", 30.0),
    ("drag_frame_p50", "Handle drag, median frame", "ms", 1.5),
    ("drag_frame_p90", "Handle drag, 90th percentile frame", "ms", 2.5),
    ("drag_frame_p99", "Handle drag, 99th percentile frame", "ms", 8.0),
    ("drag_slow_frames_percent", "Handle drag, frames over 25 ms", "%", 3.0),
    ("long_press_card", "Long press to selection card shown", "ms", 20.0),
    ("release_card_drawn", "Release to selection card drawn", "ms", 20.0),
    ("highlight_tap_card", "Tap a highlight to its card drawn", "ms", 20.0),
    ("highlight_tap_frames", "Tap a highlight again, frames until its card is drawn", "ms", 8.0),
    ("highlight_scroll_p50", "Scroll a page of highlights with notes, median frame", "ms", 1.5),
    ("highlight_scroll_p90", "Scroll a page of highlights with notes, 90th percentile frame", "ms", 2.5),
    ("menu_open", "Reader menu open", "ms", 20.0),
    ("text_mode_enter", "Text Mode enter", "ms", 30.0),
]


ACTION_METRICS = {
    "lists": ("highlights_first_open", "notes_first_open", "notes_after_highlights", "highlights_again"),
    "drag": ("drag_frame_p50", "drag_frame_p90", "drag_frame_p99", "drag_slow_frames_percent"),
    "long-press": ("long_press_card", "release_card_drawn"),
    "highlight-tap": ("highlight_tap_card", "highlight_tap_frames"),
    "highlight-scroll": ("highlight_scroll_p50", "highlight_scroll_p90"),
    "menu": ("menu_open",),
    "text-mode": ("text_mode_enter",),
}


class Side:
    def __init__(self, apk):
        self.apk = apk
        self.version = "unknown"
        self.samples = {key: [] for key, _, _, _ in METRICS}
        self.missing = {}
        self.probe = Probe()


def measure_round(device, side, only, record):
    side.version = install(device, side.apk)
    open_reader(device, TEXT_DOCUMENT)
    time.sleep(SETTLE_SECONDS)
    for name, action in ACTIONS:
        if (only and name not in only) or name in side.missing:
            continue
        try:
            values = action(device, side.probe)
        except NotAvailable as reason:
            if record:
                raise RuntimeError(f"{side.apk.name}: {name} ran in the warm up but not later: {reason}")
            side.missing[name] = str(reason)
            print(f"  {side.apk.name}: {name} not available, {reason}", flush=True)
            continue
        if record:
            for key, value in values.items():
                side.samples[key].append(value)


def measure(device, old_apk, new_apk, runs, only):
    sides = (Side(old_apk), Side(new_apk))
    for repeat in range(runs + 1):
        for side in sides:
            measure_round(device, side, only, record=repeat > 0)
        print(f"  {'warm up' if repeat == 0 else f'repeat {repeat} of {runs}'} done on both builds", flush=True)
    return sides


def summary(values):
    return statistics.median(values), min(values), max(values)


def cell(values, unit):
    if not values:
        return "not available"
    median, low, high = summary(values)
    return f"{median:.1f} {unit} ({low:.1f} to {high:.1f})"


def verdict(old, new, slack, warn_ratio, fail_ratio):
    if not old or not new:
        return "not judged", None
    old_median = statistics.median(old)
    new_median = statistics.median(new)
    warn_limit = old_median * warn_ratio + slack
    fail_limit = old_median * fail_ratio + slack
    if new_median > fail_limit:
        return "FAIL", (warn_limit, fail_limit)
    if new_median > warn_limit:
        return "WARN", (warn_limit, fail_limit)
    return "pass", (warn_limit, fail_limit)


def report(old_label, old, new_label, new, warn_ratio, fail_ratio, only=None):
    lines = [f"| Action | Old: {old_label} | New: {new_label} | Warn, fail above | Result |",
             "|---|---|---|---|---|"]
    results = []
    for key, label, unit, slack in METRICS:
        if only and not any(key in ACTION_METRICS[action] for action in only):
            continue
        result, limits = verdict(old[key], new[key], slack, warn_ratio, fail_ratio)
        results.append(result)
        limit_text = f"{limits[0]:.1f}, {limits[1]:.1f} {unit}" if limits else "-"
        lines.append(f"| {label} | {cell(old[key], unit)} | {cell(new[key], unit)} | {limit_text} | {result} |")
    lines.append("")
    lines.append("Medians with the fastest and slowest measured repeat in brackets.")
    if "FAIL" in results:
        overall = "FAIL, the new build is slower"
    elif "not judged" in results:
        overall = "FAIL, a measurement is unavailable"
    elif "WARN" in results:
        overall = "WARN, the new build may be slower"
    else:
        overall = "PASS"
    return "\n".join(lines), overall


def positive(text):
    value = float(text)
    if value <= 0:
        raise argparse.ArgumentTypeError("must be above 0")
    return value


def main():
    parser = argparse.ArgumentParser(
        description="Time the same actions on two builds of MJ PDF on one emulator, alternating the builds every "
                    "repeat so a change in emulator load hits both alike. "
                    "Fails when the new build's median is above the fail ratio times the old median or a "
                    "measurement is unavailable, warns above the warn ratio.")
    parser.add_argument("--old", type=Path, required=True, metavar="APK", help="the last release APK")
    parser.add_argument("--new", type=Path, required=True, metavar="APK", help="the APK about to ship")
    parser.add_argument("--serial", required=True, help="a leased emulator that allows adb root")
    parser.add_argument("--runs", type=int, default=5, help="measured repeats per action after one warm up, default 5")
    parser.add_argument("--warn-ratio", type=positive, default=1.15, help="warn above this new over old, default 1.15")
    parser.add_argument("--fail-ratio", type=positive, default=1.5, help="fail above this new over old, default 1.5")
    parser.add_argument("--report", type=Path, metavar="PATH", help="also write the table to this file")
    parser.add_argument("--only", action="append", choices=[name for name, _ in ACTIONS], metavar="ACTION",
                        help="measure only this action, repeatable: " + ", ".join(name for name, _ in ACTIONS))
    options = parser.parse_args()
    if options.runs < 1:
        parser.error("--runs must be at least 1")
    if options.fail_ratio < options.warn_ratio:
        parser.error("--fail-ratio must not be below --warn-ratio")
    for apk in (options.old, options.new):
        if not apk.is_file():
            parser.error(f"{apk} does not exist")

    device = Device(options.serial)
    device.adb("root")
    device.adb("wait-for-device")
    try:
        push_fixtures(device)
        old_side, new_side = measure(device, options.old, options.new, options.runs, options.only)
    finally:
        device.shell("rm", "-rf", DEVICE_DIRECTORY, check=False)
        device.shell("am", "force-stop", PACKAGE, check=False)
        device.adb("unroot", check=False)
    table, overall = report(f"{options.old.name} {old_side.version}", old_side.samples,
                            f"{options.new.name} {new_side.version}", new_side.samples,
                            options.warn_ratio, options.fail_ratio, options.only)
    text = f"{table}\n\nVerdict: {overall}\n"
    print("\n" + text, end="")
    if options.report:
        options.report.write_text(text, encoding="utf-8")
    return 1 if overall.startswith("FAIL") else 0


if __name__ == "__main__":
    sys.exit(main())
