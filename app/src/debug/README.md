# Phone checks (debug builds only)

Phase 0 checks for SMS, offline speech and the widget pop-up. Nothing here ships in release builds.
The speech check is offline only. It never uses an online provider.

## On the phone

1. Turn on Developer options and USB debugging. On HyperOS also turn on "Install via USB"
   (the name may differ by version).
2. Connect the phone and run `.\gradlew.bat installDebug` from the project folder.
3. Open the **Spendember checks** icon (not the Spendember icon).
4. Do the three checks. Follow the steps on each card, then tap Pass or Fail.
5. Tap **Copy results** and paste the text where you want it.

The copied text has phone and Android versions, verdicts, counts, times and message lengths.
It has no message bodies, sender numbers or spoken words.

## SMS on an emulator

1. Start an emulator, run `installDebug`, open the checks and tap **Allow SMS**.
2. Send an invented message:

       adb emu sms send 5551001 "INVENTED: Rs 10 debited from test account"

3. The received count goes up. The sender shows as a phone number.
4. Tap **Count inbox**. Missed should be 0.

Use only invented text. Never paste a real bank message into a command.
