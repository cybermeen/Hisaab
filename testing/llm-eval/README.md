# Testing the Groq message reader

Everything here tests how well Hisaab reads bank and wallet alerts with the Groq LLM.

| File | What it is |
|---|---|
| `samples.jsonl` | Test alerts, one per line, each with the answer Hisaab should get |
| `last-report.md` | The latest accuracy report (rewritten on every run) |
| `send_to_emulator.py` | Sends alerts into the app on the emulator, so you can see them on screen |

## 1. Accuracy report (no phone needed)

Runs every sample through Groq using the app's own code (masking, prompt, reading the reply, Review rules)
and scores each field. The on-phone parser is scored on the same samples for comparison.

```bash
./gradlew testDebugUnitTest --tests '*LlmEvalTest*' -PllmEval=true
```

Options: `-PllmOnly=hbl-,ubl-03` runs only those ids; `-PllmModel=openai/gpt-oss-120b` tries another model.
Needs `groq.apiKey` in `local.properties`. Groq's free tier allows about 8 alerts a minute and 1,000
requests a day, so the full set takes around 20 minutes and uses about 160 of the day's requests.

## 2. See them in the app

Start the emulator, install the debug build (`./gradlew installDebug`), finish set-up with SMS access allowed
and AI help turned on (it is off until you choose it; later it is under Settings > Privacy and security), then:

```bash
python3 testing/llm-eval/send_to_emulator.py hbl- sada- --delay 8
python3 testing/llm-eval/send_to_emulator.py --text "PKR 500 spent at KFC on card 4471" --sender HBL
```

Watch what each alert became: `adb logcat -s HisaabCapture:D HisaabDebug:I`

## Adding real alerts

Add one line per alert to `samples.jsonl`. Mask account and card numbers, your name, CNIC and balances first;
keep the amount, the merchant or person, and the wording exactly as the bank wrote it.

```json
{"id": "real-hbl-01", "from": "sms", "sender": "HBL", "text": "PKR 1,250.00 spent at ...", "expect": {"kind": "transaction", "amount": 1250, "direction": "debit", "who": "IMTIAZ", "category": ["Food"], "outcome": ["saved"]}}
```

- `from`: `sms` (bank SMS) or `app` (wallet notification). `sender`: the SMS sender as it appears on the phone.
- `kind`: `transaction`; `ignored` (OTP, promotion, reminder, declined payment); or `not_sent` (never sent to Groq: no amount, or an OTP).
- `who`: who was paid or who paid you; `null` if the message names nobody. Leave it out to not score it.
- `category`: any of the acceptable categories (Food, Transport, Bills, Shopping, Healthcare, Subscriptions, Entertainment, Other); `"none"` allows no category.
- `outcome`: what the app should do: `saved`, `review`, or `ignored` (any of the listed ones passes).
- `cash`: `true` for ATM or cash withdrawals. `own`: `true` for moves between your own accounts (wallet top-ups, card bill payments).
