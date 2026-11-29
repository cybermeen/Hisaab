# Groq reader accuracy

## Current sample set (177 alerts)

| Reader | Every field right |
|---|---|
| AI help on | 175 of 177 (99%) |
| Parser on the phone only | 143 of 177 (80%) |

The AI help figure is put together from two runs (165 samples on `openai/gpt-oss-20b`, 10 on the backup
`openai/gpt-oss-120b`), because Groq's free daily limit stopped a single full run of the final version. Run the
full test again before quoting it anywhere.

## Earlier complete runs (smaller sets)

| Run | Model | Samples | Every field right | Parser on the phone only |
|---|---|---|---|---|
| Full set at the time, after prompt tuning | `openai/gpt-oss-20b` | 155 | **147 (94%)** | 122 (78%) |
| Real UBL and Bank Alfalah alerts (anonymised) and fixed cases | `openai/gpt-oss-120b` | 36 | **35 (97%)** | 31 (86%) |
| Own-name cases (own transfers, ATM, fee, look-alike name) | `openai/gpt-oss-120b` | 6 | **6 (100%)** | 6 (100%) |

Field scores on the 155-sample run: amount 100%, debit or credit 100%, who 99%, category 100%, cash 100%,
own transfer 96%, outcome (saved, Review or ignored) 98%.

Misses found then, fixed afterwards and checked on the affected samples: mobile top-ups marked as own transfers,
credit card bill payments not marked as own transfers, and a bounced cheque read as a payment. Still open: an
unnamed Alfalah credit ("PKR 94.00 Credited to your A/C") is sometimes marked as an own transfer. It goes to
Review either way.

Running `./gradlew testDebugUnitTest --tests '*LlmEvalTest*' -PllmEval=true` replaces this file with a fresh
report. A run where more than 10% of requests fail (usually the daily limit) is not saved.
