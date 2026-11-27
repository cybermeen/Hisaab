# Groq reader accuracy

The latest complete runs (a full run again needs Groq's daily token budget for the model; see README).

| Run | Model | Samples | Every field right | On-phone parser alone |
|---|---|---|---|---|
| Full set after prompt tuning | `openai/gpt-oss-20b` | 155 | **147 (94%)** | 122 (78%) |
| Real UBL and Bank Alfalah alerts (anonymised) + fixed cases | `openai/gpt-oss-120b` | 36 | **35 (97%)** | 31 (86%) |
| Your-name cases (own transfers, ATM, fee, look-alike name) | `openai/gpt-oss-120b` | 6 | **6 (100%)** | 6 (100%) |

Field scores on the 155-sample run (20b): amount 100%, debit or credit 100%, who 99%, category 100%, cash 100%,
own transfer 96%, outcome (saved / Review / ignored) 98%.

Known misses at that point, fixed afterwards and confirmed on the affected samples: mobile top-ups marked as own
transfers, credit card bill payments not marked as own transfers, a bounced cheque read as a payment. Still open: an
unnamed Alfalah credit ("PKR 94.00 Credited to your A/C") is sometimes marked as an own transfer; it goes to Review
either way.

Run `./gradlew testDebugUnitTest --tests '*LlmEvalTest*' -PllmEval=true` to replace this file with a fresh report.
A run where more than 10% of requests fail (usually the daily limit) is not saved.
