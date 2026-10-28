# Hisaab capture tests (Windows PowerShell / Android Studio Terminal).
# Needs: the DEBUG build installed, onboarding finished with HBL, SadaPay and NayaPay selected, phone connected (adb devices).
# Run one section at a time:   . .\testing\hisaab-test.ps1   then call e.g.   Setup ; Clear ; Unclear
# Each step says what you should see in the app. Watch results live with:   adb logcat -s HisaabDebug

$pkg = "com.example.hisaab"
$rcv = "$pkg/.debug.DebugCaptureReceiver"

function Sms($sender, $body)   { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_SMS --es sender $sender --es body '$body'" | Out-Null; Write-Host "SMS from $sender sent" }
function Notify($body)         { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_NOTIFY --es body '$body'" | Out-Null; Write-Host "Wallet alert posted" }

function Setup {
    # Grants that a sideloaded user would give by hand. adb installs are not 'restricted', so these work directly.
    adb shell pm grant $pkg android.permission.RECEIVE_SMS
    adb shell pm grant $pkg android.permission.READ_SMS
    adb shell pm grant $pkg android.permission.RECORD_AUDIO
    adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS
    adb shell cmd notification allow_listener "$pkg/$pkg.data.capture.HisaabNotificationListener"
    # Adds the 'Test wallet' source: notifications this app posts go through the real notification listener.
    adb shell "am broadcast -n $rcv -a $pkg.DEBUG_TEST_SOURCES" | Out-Null
    Write-Host "Setup done. Home chip should read 'Capturing'."
}

# T1 / FR1 / FR3: a clear bank SMS is counted with no typing. Expect: Rs 1,250.00 at Imtiaz Super Market, Shopping, total goes up.
function Clear   { Sms HBL "PKR 1,250.00 spent at IMTIAZ SUPER MARKET on card ending 4471. Avl balance PKR 90,000." }

# T5 / T6 / FR6 / IR2: unknown merchant goes to Review and is NOT counted. Expect banner '1 need review - Rs 650.00 not counted' ABOVE the total.
function Unclear { Sms HBL "Rs.650.00 has been debited from your account ending 4471 at KEENU*4471." }

# T9 / FR12 / S16: open the KEENU item, change category to Food. Expect 'Always categorise KEENU* as Food?'. Tap Yes, then:
function RuleCheck { Sms HBL "Rs.300.00 has been debited from your account ending 4471 at KEENU*9912." }   # Expect: auto Food, counted.

# NFR4: the same message twice. Expect only ONE record; logcat shows 'sms -> REPLAY' the second time.
function Replay  { Sms HBL "PKR 777.00 spent at Savour Foods on card ending 4471."; Sms HBL "PKR 777.00 spent at Savour Foods on card ending 4471." }

# T7 / T10 / FR7 / FR8 / FR20 / Scenario 3: one transfer seen from two sources, seconds apart.
# Expect: 'Possible duplicate' in Review, neither counted. Compare -> 'Linked because the same amount, Rs 5,000.00, arrived from HBL and Test wallet'.
# Tap "It's one transfer: merge" -> total does NOT change, Home shows 'Rs 5,000.00 in 1 transfer not counted as spending'.
function Clash   { Sms HBL "Rs.5,000.00 debited from your account ending 4471 at NayaPay."; Start-Sleep -Seconds 5; Notify "Rs 5,000 received from HBL in your wallet" }

# FR2: a wallet push notification is captured. Expect: Rs 320.00 Bykea, Transport, source 'Test wallet'.
function Wallet  { Notify "You paid Rs. 320 to Bykea" }

# Privacy: OTP and promotions are never stored. Expect: nothing new on Home; Capture health log shows 'Ignored - OTP, not stored' and 'Ignored - promotional'.
function Ignored { Sms HBL "Your OTP is 482913. Do not share it with anyone."; Sms HBL "Big sale 20% off at partner stores. Click http://offer.example" }

# 7.2 case 2: unreadable message. Expect amber card 'A message from HBL could not be read. Add it manually?'
function Unreadable { Sms HBL "Your e-statement for this month is ready." }

# 7.2 case 3: refund. Expect a '+Rs 1,000.00' row with a 'Credit' chip; the Shopping total goes down by 1,000.
function Refund  { Sms HBL "Refund of PKR 1,000.00 credited to your account from KHAADI." }

# T14 / ATM: cash withdrawal goes to Review as 'Cash withdrawal'.
function Atm     { Sms HBL "Rs 800 withdrawn at ATM Gulshan from your account." }

# --- Real SMS path (EMULATOR only): exercises the real SmsReceiver and inbox catch-up, i.e. bugs B1 and B2. ---
# TestBank adds a bank source whose sender is the emulator number 1234. Then:
#   EmuSms "PKR 450 spent at Imtiaz on card."     -> appears ONCE on Home
#   adb shell am force-stop com.example.hisaab    -> reopen the app: still ONCE (catch-up recognised it; before the fix it doubled)
#   adb shell am force-stop com.example.hisaab ; EmuSms "PKR 990 spent at Savour Foods on card."
#                                                  -> a force-stopped app gets no broadcasts; open the app and the Rs 990 appears (catch-up on open)
function TestBank { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_TEST_SOURCES --es sender 1234" | Out-Null; Write-Host "Test bank (sender 1234) added" }
function EmuSms($body) { adb emu sms send 1234 $body; Write-Host "Emulator SMS sent from 1234" }

# Fills an EMPTY ledger with the Figma sample data (Home: Rs 18,420 of Rs 25,000, 3 need review, Rs 2,400 not counted).
function Demo    { adb shell "am broadcast -n $rcv -a $pkg.DEBUG_DEMO" | Out-Null; Write-Host "Demo data requested (only loads into an empty ledger)" }

# NFR1: the APK must not request INTERNET. Point it at the APK you will hand in. Prints nothing for INTERNET = good.
function CheckNoInternet($apk) { & "$env:LOCALAPPDATA\Android\Sdk\build-tools\$((Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools" | Sort-Object Name | Select-Object -Last 1).Name)\aapt2.exe" dump permissions $apk }
