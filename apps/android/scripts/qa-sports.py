#!/usr/bin/env python3
"""Verify native Prakhar sport summaries and a persisted correction on an emulator."""
import argparse
from pathlib import Path
import re
import runpy

SharedDevice = runpy.run_path(str(Path(__file__).with_name("qa-development.py")))["Device"]


class Device(SharedDevice):
    def find(self, label, contains=False, scroll=False):
        if not scroll:
            return super().find(label, contains=contains)
        root = self.dump()
        matched = self.matching(root, label, contains)
        for down in (True, False):
            if matched is not None:
                break
            for _ in range(6):
                previous = self.position(root)
                self.swipe(root, down)
                root = self.dump()
                matched = self.matching(root, label, contains)
                if matched is not None or self.position(root) == previous:
                    break
        if matched is None:
            visible = ", ".join(filter(None, (item.get("text") for item in root.iter("node"))))
            raise AssertionError(f"Expected {label}. Visible labels were {visible}.")
        return matched

    def swipe(self, root, down):
        containers = [node for node in root.iter("node") if node.get("scrollable") == "true" and
                      node.get("class") == "android.widget.ScrollView"]
        if not containers:
            return super().swipe(root, down)
        left, top, right, bottom = self.bounds(containers[0])
        x = left + (right - left) // 35
        upper = top + (bottom - top) // 6
        lower = bottom - (bottom - top) // 6
        start, finish = (lower, upper) if down else (upper, lower)
        self.adb("shell", "input", "swipe", str(x), str(start), str(x), str(finish), "280")

    @staticmethod
    def position(root):
        return tuple((n.get("text"), n.get("content-desc"), n.get("bounds")) for n in root.iter("node"))

PACKAGE = "org.prakhar.field"
GROUPS = {
    "Badminton": "Court", "Athletics": "Track", "Cricket": "Field", "Football": "Field", "Hockey": "Field",
    "Swimming": "Pool", "Volleyball": "Court", "Gymnastics": "Hall", "Table tennis": "Court",
    "Basketball": "Court", "Kabaddi": "Court", "Handball": "Court", "Wrestling": "Records",
    "Boxing": "Records", "Judo": "Records", "Archery": "Records",
}

FIXTURES = {
    "Badminton": ("On-time returns", "8 / 10"),
    "Athletics": ("Latest lap gap", "4 s"),
    "Cricket": ("Balls on target", "8 / 12"),
    "Football": ("Controlled escapes", "7 / 10"),
    "Hockey": ("Controlled entries", "2 / 3"),
    "Swimming": ("Mean length time", "18.9 s"),
    "Volleyball": ("Usable first passes", "2 / 4"),
    "Gymnastics": ("Uninterrupted transitions", "3 / 4"),
    "Table tennis": ("In-zone returns", "2 / 4"),
    "Basketball": ("Offensive rebounds", "2 / 4"),
    "Kabaddi": ("Scoring raids", "2 / 4"),
    "Handball": ("Breaks with a shot", "2 / 4"),
    "Wrestling": ("Reconciled bouts", "1 / 2"),
    "Boxing": ("Rounds completed", "2 / 3"),
    "Judo": ("Verified matches", "2 / 3"),
    "Archery": ("Published results", "2 / 3"),
}


def open_sports(device):
    device.adb("shell", "am", "force-stop", PACKAGE)
    device.adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
    device.tap("Sports")
    device.find("Sport sessions")
    device.group = "All"


def open_example(device, sport):
    group = GROUPS[sport]
    if device.group != group:
        device.tap("Filter sports", scroll=True)
        device.tap(group)
        device.group = group
    device.tap(sport, scroll=True)
    device.tap("Open fictional example")


def check_example(device, sport):
    metric, expected = FIXTURES[sport]
    open_example(device, sport)
    visible = device.dump()
    for label in ("FICTIONAL EXAMPLE", metric.upper(), expected):
        if device.matching(visible, label) is None:
            device.find(label, scroll=True)
    print(f"PASS {sport} {metric}, {expected}", flush=True)


def change_cricket(device, call, reason):
    device.tap("Delivery 8.", contains=True, scroll=True)
    device.tap("Inside" if call == "Outside" else "Outside", scroll=True)
    device.tap(call)
    field = device.find("Required to preserve the audit trail", scroll=True)
    assert field.get("class") == "android.widget.EditText", "Expected revision reason input."
    device.tap_node(field)
    device.adb("shell", "input", "text", reason.replace(" ", "%s"))
    ime = device.adb("shell", "dumpsys", "input_method")
    if re.search(r"(?:mInputShown|mIsInputViewShown)\s*=\s*true", ime):
        device.adb("shell", "input", "keyevent", "4")
    device.tap("Save revision", scroll=True)
    device.find("7 / 12" if call == "Outside" else "8 / 12", scroll=True)


def check_cricket_revision(device, keep):
    open_sports(device)
    open_example(device, "Cricket")
    device.find("8 / 12", scroll=True)
    reason = "QA frame review moved delivery outside"
    change_cricket(device, "Outside", reason)
    open_sports(device)
    open_example(device, "Cricket")
    device.find("7 / 12", scroll=True)
    device.tap("Delivery 8.", contains=True, scroll=True)
    device.find("Correction history", scroll=True)
    device.find(reason, scroll=True)
    device.find("Reviewed call Inside", contains=True, scroll=True)
    if not keep:
        device.tap("← Session", scroll=True)
        change_cricket(device, "Inside", "Restore original fictional fixture after QA")
    print("PASS cricket revision 8 / 12 to 7 / 12, original evidence and restart persistence", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable emulator adb serial")
    parser.add_argument("--sport", action="append", choices=FIXTURES, help="Select one or more sports")
    parser.add_argument("--correction", action="store_true", help="Amend delivery eight and verify revision after restart")
    parser.add_argument("--keep-correction", action="store_true", help="Leave the fictional cricket result at 7 / 12")
    args = parser.parse_args()
    if not re.fullmatch(r"emulator-\d+", args.serial):
        parser.error("Use a disposable Android emulator.")
    device = Device(args.serial)
    open_sports(device)
    for sport in args.sport or sorted(FIXTURES, key=lambda name: GROUPS[name]):
        check_example(device, sport)
        device.tap("← " + sport + " sessions", scroll=True)
        device.tap("← Sports")
    if args.correction:
        check_cricket_revision(device, args.keep_correction)


if __name__ == "__main__":
    main()
