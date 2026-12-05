#!/usr/bin/env python3
"""Smoke test the archive, exact-sample review and AR fallback on a disposable emulator."""
import argparse
from pathlib import Path
import re
import runpy
import time

Device = runpy.run_path(str(Path(__file__).with_name("qa-development.py")))["Device"]
PACKAGE = "org.prakhar.field"


def wait_for(device, text, seconds=50):
    stop = time.monotonic() + seconds
    while time.monotonic() < stop:
        try:
            return device.find(text, contains=True)
        except AssertionError:
            time.sleep(1)
    raise AssertionError(f"Timed out waiting for {text}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--squat-uri", required=True, help="Indexed MediaStore URI for the pinned portrait pose_squats.mp4")
    parser.add_argument("--screenshots", type=Path)
    options = parser.parse_args()
    if not re.fullmatch(r"emulator-\d+", options.serial):
        parser.error("Use a disposable emulator.")
    if not re.fullmatch(r"content://media/external(?:_primary)?/video/media/\d+", options.squat_uri):
        parser.error("Use the pose fixture's MediaStore URI.")
    device = Device(options.serial)
    device.screenshots = options.screenshots
    if options.screenshots:
        options.screenshots.mkdir(parents=True, exist_ok=True)

    device.adb("shell","am","force-stop",PACKAGE)
    device.adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity","-a","android.intent.action.VIEW",
               "-d",options.squat_uri,"-t","video/mp4","--grant-read-uri-permission")
    wait_for(device,"65/65 seen")
    device.tap("Badminton",contains=True)
    device.tap("Squat check")
    device.tap("Pin pose")
    device.tap("2 cycles")
    device.tap("Tools")
    device.tap("Inspect estimated 3D pose")
    device.capture("estimated-3d")
    device.tap("Rotate")
    device.tap("Back to frame")
    device.tap("Save review")
    device.tap("Retain sampled images")
    device.tap("Retain original video privately")
    device.tap("Save")
    wait_for(device,"Saved locally")
    device.adb("shell","am","force-stop",PACKAGE)
    device.adb("shell","am","start","-W","-n",PACKAGE+"/.MainActivity")
    device.tap("History")
    device.tap("Clip · Squat check · 2 cycles",contains=True)
    device.tap("Open")
    wait_for(device,"65/65 seen")
    device.capture("archive-restored")
    archived = device.adb("shell","run-as",PACKAGE,"find","files/motion-reviews","-name","source.mp4.enc")
    assert archived.strip(), "Expected private encrypted original."
    device.tap("Tools")
    device.tap("Play original video")
    for _ in range(10):
        resumed = device.adb("shell","dumpsys","activity","activities")
        if re.search(r"topResumedActivity=.*SourcePlayerActivity",resumed):
            break
        time.sleep(1)
    else:
        raise AssertionError("Original player did not open.")
    time.sleep(2)
    device.capture("original-playback")
    device.adb("shell","input","keyevent","4")
    device.tap("AR court")
    device.tap("Start AR")
    wait_for(device,"support",30)
    device.capture("ar-support")
    device.tap("Back")
    device.tap("Tools")
    device.tap("Assessment stations")
    device.find("Assessment day")
    device.capture("assessment")
    print("PASS pose samples, comparison, estimated 3D, encrypted archive and original playback, AR fallback, assessment navigation.")


if __name__ == "__main__":
    main()
