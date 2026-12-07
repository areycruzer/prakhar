# Native sport verification

Use a disposable Android emulator with the Prakhar debug APK already installed. The harness uses JDK 17, Android platform 34 and Build Tools 34.0.0. It signs a temporary instrumentation APK with the same standard debug key. The temporary build directory is removed on exit.

From the repository root, run the full activity sweep.

```sh
apps/android/scripts/qa-sports-instrument.sh emulator-5586
```

This starts each activity using its internal sport ID, clicks **Open fictional example** and checks that the native view displays the fictional source label, discipline-specific metric name and expected measurement. This exercises the Android screen and the local SQLite examples. Use a fresh installation on the disposable emulator, or start with unmodified fictional examples. The generated instrumentation APK can be removed from the emulator with `adb -s emulator-5586 uninstall org.prakhar.field.qa.sports`.

The separate activity-driver script uses the public app launcher, Android UI hierarchy, and actual taps. It checks the cricket fixture before and after a correction and verifies the revised result after force stop. It then restores the original fictional score by recording a new revision.

```sh
python3 apps/android/scripts/qa-sports.py --serial emulator-5586 --sport Cricket --correction
```

Omit `--sport` to check every discipline using UI taps, including the sport filters. The instrumentation sweep is faster when checking repeated builds.

These checks verify review workflows and recorded outcomes for fixtures. Physical venue capture, sport-specific computer vision accuracy and ARCore tracking have separate device acceptance tests.
