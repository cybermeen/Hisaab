#!/usr/bin/env bash
# Hisaab capture tests (macOS / Linux / Git Bash). Same steps as hisaab-test.ps1.
# Usage: source testing/hisaab-test.sh   then run e.g.   setup; clear_sms; unclear
pkg=com.example.hisaab
rcv=$pkg/.debug.DebugCaptureReceiver
sms()    { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_SMS --es sender $1 --es body '$2'" >/dev/null; echo "SMS from $1 sent"; }
notify() { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_NOTIFY --es body '$1'" >/dev/null; echo "Wallet alert posted"; }
setup() {
  for p in RECEIVE_SMS READ_SMS RECORD_AUDIO POST_NOTIFICATIONS; do adb shell pm grant $pkg android.permission.$p; done
  adb shell cmd notification allow_listener "$pkg/$pkg.data.capture.HisaabNotificationListener"
  adb shell "am broadcast -n $rcv -a $pkg.DEBUG_TEST_SOURCES" >/dev/null; echo "Setup done"
}
clear_sms()  { sms HBL "PKR 1,250.00 spent at IMTIAZ SUPER MARKET on card ending 4471. Avl balance PKR 90,000."; }
unclear()    { sms HBL "Rs.650.00 has been debited from your account ending 4471 at KEENU*4471."; }
rule_check() { sms HBL "Rs.300.00 has been debited from your account ending 4471 at KEENU*9912."; }
replay()     { sms HBL "PKR 777.00 spent at Savour Foods on card ending 4471."; sms HBL "PKR 777.00 spent at Savour Foods on card ending 4471."; }
clash()      { sms HBL "Rs.5,000.00 debited from your account ending 4471 at NayaPay."; sleep 5; notify "Rs 5,000 received from HBL in your wallet"; }
wallet()     { notify "You paid Rs. 320 to Bykea"; }
ignored()    { sms HBL "Your OTP is 482913. Do not share it with anyone."; sms HBL "Big sale 20% off at partner stores. Click http://offer.example"; }
unreadable() { sms HBL "Your e-statement for this month is ready."; }
refund()     { sms HBL "Refund of PKR 1,000.00 credited to your account from KHAADI."; }
atm()        { sms HBL "Rs 800 withdrawn at ATM Gulshan from your account."; }
# Real SMS path, EMULATOR only (bugs B1/B2): test_bank; emu_sms "PKR 450 spent at Imtiaz on card."; force-stop; reopen -> still one record.
test_bank()  { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_TEST_SOURCES --es sender 1234" >/dev/null; echo "Test bank (sender 1234) added"; }
emu_sms()    { adb emu sms send 1234 "$1"; }
demo()       { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_DEMO" >/dev/null; echo "Demo data requested"; }
# Prints the APK's permissions. INTERNET is listed (used only by the Groq message reader).
check_no_internet() { "$ANDROID_HOME"/build-tools/$(ls "$ANDROID_HOME"/build-tools | sort -V | tail -1)/aapt2 dump permissions "$1"; }
