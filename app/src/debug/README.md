# Phone checks (debug builds only)

Phase 0 checks for offline speech and the widget pop-up. Nothing here ships in release builds.
The speech check is offline only. It never uses an online provider.

## On the phone

1. Turn on Developer options and USB debugging. On HyperOS also turn on "Install via USB"
   (the name may differ by version).
2. Connect the phone and run `.\gradlew.bat installDebug` from the project folder.
3. Open the **Spendember checks** icon (not the Spendember icon).
4. Do the two checks. Follow the steps on each card, then tap Pass or Fail.
5. Tap **Copy results** and paste the text where you want it.

The copied text has phone and Android versions, verdicts, counts and times.
It has no spoken words.
