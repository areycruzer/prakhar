#!/usr/bin/env python3
"""Exercise Prakhar's development UI on a disposable Android emulator."""
import argparse
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "org.prakhar.field"
REMOTE_XML = "/sdcard/prakhar-development-qa.xml"


class Device:
    def __init__(self, serial, screenshots=None):
        self.screenshots = screenshots
        if screenshots:
            screenshots.mkdir(parents=True, exist_ok=True)
        self.command = ["adb", "-s", serial]
        self.serial = serial
        boot = self.adb("shell", "getprop", "sys.boot_completed").strip()
        if boot != "1":
            raise RuntimeError("The Android emulator must finish booting first.")
        result = self.adb("shell", "wm", "size")
        self.width, self.height = map(int, re.findall(r"(\d+)x(\d+)", result)[-1])

    def adb(self, *args):
        return subprocess.run(
            [*self.command, *args], check=True, capture_output=True, text=True, timeout=35
        ).stdout

    def dump(self):
        error = None
        for _ in range(3):
            try:
                self.adb("shell", "uiautomator", "dump", REMOTE_XML)
                return ET.fromstring(self.adb("exec-out", "cat", REMOTE_XML))
            except (ET.ParseError, subprocess.SubprocessError) as exc:
                error = exc
                time.sleep(.4)
        raise RuntimeError("Could not read Android UI hierarchy.") from error

    @staticmethod
    def labels(node):
        return (node.get("text", ""), node.get("content-desc", ""))

    def matching(self, root, label, contains=False, node_class=None):
        label = label.casefold()
        return next((node for node in root.iter("node")
                     if (node_class is None or node.get("class") == node_class) and any(
                         (label in value.casefold() if contains else label == value.casefold())
                         for value in self.labels(node)
                     )), None)

    @staticmethod
    def bounds(node):
        return tuple(map(int, re.findall(r"-?\d+", node.get("bounds", ""))))

    def tap_node(self, node):
        left, top, right, bottom = self.bounds(node)
        self.adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
        time.sleep(.24)

    def swipe(self, root, down):
        scrollable = [n for n in root.iter("node") if n.get("scrollable") == "true"]
        if scrollable:
            left, top, right, bottom = self.bounds(scrollable[-1])
        else:
            left, top, right, bottom = 0, self.height // 4, self.width, self.height * 4 // 5
        x = (left + right) // 2
        upper = top + (bottom - top) // 6
        lower = bottom - (bottom - top) // 6
        start, finish = (lower, upper) if down else (upper, lower)
        self.adb("shell", "input", "swipe", str(x), str(start), str(x), str(finish), "360")

    def find(self, label, contains=False, scroll=False, node_class=None):
        root = self.dump()
        node = self.matching(root, label, contains, node_class)
        if node is not None:
            return node
        if scroll:
            for direction in (True, False):
                for _ in range(8):
                    self.swipe(root, direction)
                    root = self.dump()
                    node = self.matching(root, label, contains, node_class)
                    if node is not None:
                        return node
        visible = ", ".join(filter(None, (item.get("text") for item in root.iter("node"))))
        raise AssertionError(f"Expected {label}. Visible labels were {visible}.")

    def tap(self, label, contains=False, scroll=False):
        print(f"Tap {label}", flush=True)
        self.tap_node(self.find(label, contains=contains, scroll=scroll))

    def edit(self, label, value):
        print(f"Enter {label}", flush=True)
        if not re.fullmatch(r"[A-Za-z0-9 .-]+", value):
            raise ValueError("Use ASCII test strings.")
        node = self.find(label, scroll=True, node_class="android.widget.EditText")
        self.tap_node(node)
        old = node.get("text", "")
        if old and old != label and node.get("hint", "") != old:
            self.adb("shell", "input", "keyevent", "KEYCODE_MOVE_END", *(["KEYCODE_DEL"] * len(old)))
        self.adb("shell", "input", "text", value.replace(" ", "%s"))
        ime = self.adb("shell", "dumpsys", "input_method")
        if re.search(r"(?:mInputShown|mIsInputViewShown)\s*=\s*true", ime):
            self.adb("shell", "input", "keyevent", "4")
        self.find(label, scroll=True)

    def capture(self, name):
        if self.screenshots is not None:
            image = subprocess.run([*self.command, "exec-out", "screencap", "-p"],
                                   check=True, capture_output=True, timeout=10).stdout
            (self.screenshots / (name + ".png")).write_bytes(image)

    def open_app(self):
        self.adb("shell", "am", "force-stop", PACKAGE)
        self.adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
        self.tap("Athletes")

    def note_access_step(self, action, note, confirmation=False):
        self.tap(action, scroll=True)
        if confirmation:
            self.edit("Athlete who confirmed", "Noor")
        self.edit("What happened", note)
        self.tap("Save")


def check_examples(device):
    device.tap("Examples")
    device.find("Baseline and retest", scroll=True)
    device.capture("athlete-timeline")
    device.tap("English · हिन्दी", scroll=True)
    device.find("दोबारा जाँच 10 में से 8", contains=True, scroll=True)
    device.tap("Samarth")
    root = device.dump()
    if device.matching(root, "Asha ▾") is not None:
        device.tap("Asha ▾")
        device.tap("Noor")
    device.find("Seated arm review", scroll=True)
    device.tap("Request access")
    check_access(device)


def check_access(device):
    label = "QA step free court " + str(int(time.time()))
    device.edit("Access requirement", label)
    device.edit("Accountable owner", "S Gupta")
    device.tap("Save")
    # Newest requests appear first below the heading.
    device.note_access_step("Offer alternative", "Reserve an accessible court")
    device.note_access_step("Record delivery", "Replacement session completed")
    device.note_access_step("Confirm with athlete", "Athlete confirmed step free access", True)
    device.find("Athlete confirmed access", scroll=True)
    device.capture("samarth-confirmation")
    device.tap("Coverage")
    device.find("Programme coverage")
    device.capture("coverage")
    device.open_app()
    device.tap("Samarth")
    device.tap("Examples")
    device.find("Athlete confirmed access", scroll=True)
    device.find(label, scroll=True)
    print("PASS example comparison, Hindi cue, adaptive setup, access delivery, coverage and relaunch")


def check_local(device, deep):
    device.tap("Timeline")
    device.tap("Local")
    root = device.dump()
    if device.matching(root, "Create athlete") is not None:
        device.tap("Create athlete")
    else:
        device.tap("Add athlete")
    alias = "QA Athlete " + str(int(time.time()))
    device.edit("Athlete alias", alias)
    device.edit("Coach or follow-up owner", "Test Coach")
    device.tap("Save")
    device.find(alias + " ▾")
    if deep:
        device.tap("Log measurement")
        device.edit("Metric", "On-time returns")
        device.edit("Measured value", "6")
        device.edit("Unit and denominator", "of 10")
        device.edit("Conditions and protocol", "Fixed court and feeds")
        device.edit("Evidence reference", "QA record 1")
        device.tap("Save")
        device.find("6 of 10", scroll=True)
        device.tap("Review result", scroll=True)
        device.edit("Accepted value", "7")
        device.edit("Evidence and reason", "Count confirmed from review")
        device.tap("Save")
        device.find("7 of 10", scroll=True)
        device.find("Original 6 of 10", contains=True, scroll=True)
        device.tap("Use as baseline", scroll=True)
        device.edit("Target · of 10", "8")
        device.edit("Planned intervention", "Repeat same test")
        device.tap("Save")
        device.find("Matched retest pending", contains=True, scroll=True)
        device.tap("Log matched retest", scroll=True)
        device.edit("Measured value", "9")
        device.edit("Evidence reference", "QA record 2")
        device.tap("Save")
        device.find("Goal reached", contains=True, scroll=True)
    device.tap("Profile & consent", scroll=True)
    device.tap("Delete profile")
    device.find("Delete " + alias + "?")
    device.tap("Delete")
    device.open_app()
    root = device.dump()
    assert device.matching(root, alias, contains=True) is None
    print("PASS local profile creation and deletion" + (", reviewed result, goal and retest" if deep else ""))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Disposable emulator adb serial")
    parser.add_argument("--screenshots", type=Path, help="Write fictional QA screenshots to this directory")
    parser.add_argument("--deep", action="store_true", help="Exercise manual measurement, correction and retest")
    options = parser.parse_args()
    if not re.fullmatch(r"emulator-\d+", options.serial):
        parser.error("Use a disposable Android emulator serial such as emulator-5582.")
    device = Device(options.serial, options.screenshots)
    device.open_app()
    check_examples(device)
    check_local(device, options.deep)


if __name__ == "__main__":
    main()
