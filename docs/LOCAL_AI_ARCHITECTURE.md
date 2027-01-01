# Local-First AI Architecture (`noaf.ai`)

## 1. Execution Policy & Privacy Lock (`LocalPolicy.kt`)
Three explicit modes governed by `LocalPolicyGuard`:
- `LOCAL_ONLY` (default for fresh installs): zero external AI calls, zero screenshots, zero Live/WebRTC/ntfy auto-start, zero auto-mic on text requests.
- `CLOUD_TEXT_ONLY`: allows redacted structured screen text only; screenshots blocked.
- `CLOUD_VISION`: explicit opt-in for screenshots / Live media streaming.

Existing upgraded users with a previously saved provider key are preserved on `CLOUD_TEXT_ONLY` (no automatic cloud session started).

## 2. On-Device Arabic + English Intent Classifier
- **Trainer:** `tools/train_local_intent_model.mjs` (zero-dependency Node.js script)
- **Model:** Multinomial Logistic Regression (Softmax) over word + char (3–4) n-gram + bigram TF-IDF features.
- **Asset:** `android/app/src/main/assets/local_intent_model.json` (**366.6 KB**)
- **License:** Apache-2.0 (synthetic self-trained weights; zero user data, zero external copyrighted weights)
- **Evaluation (held-out distinct phrasing templates):**
  - Train size: `154`, Test size: `44`, Intents: `14` (incl. `out_of_scope`)
  - Held-out Accuracy: **86.4% (38/44)**
  - Held-out Macro-F1: **86.1%**
  - Out-of-scope rejection: **3/4**
- **Reproduce:** `node tools/train_local_intent_model.mjs`
- **Runtime:** `LocalIntentModel.kt` (pure Kotlin, zero extra native libs, schema allowlist validation, confidence + top-2 margin gating).

## 3. Versioned Screen Diff Protocol (`ScreenDiffV1.kt`)
Compact JSON format (`v=1`) with:
- Sensitive field masking (`password`, `OTP`, `CVV`, long numeric sequences).
- Deterministic `computeDiff` / `applyDiff` where `applyDiff(prev, diff) == curr` (returns `null` on rev/window mismatch to trigger full snapshot).
- Ambiguity protection: duplicate exact labels return `TargetMatch.Ambiguous` instead of guessing.

## 4. Skills Engine & Build-Time Validation (`SkillEngine.kt` + `public_skills.json`)
- 13 safe public skills in `android/app/src/main/assets/public_skills.json`.
- Zero arbitrary shell/script/eval execution.
- Validate: `node tools/validate_skills.mjs android/app/src/main/assets/public_skills.json`
- Negative fixture test: `node tools/validate_skills.mjs tools/fixtures/malicious_skill.json` (must exit `1`).

## 5. Logging & Memory Safety
- `L.kt` gates verbose/debug logs on `BuildConfig.DEBUG` and runs `LocalPolicyGuard.sanitizeLog` (masks API keys, bearer tokens, 4–8 digit OTP-like numbers).
- `LongTermMemory.kt` uses a process-wide per-canonical-file lock so multiple instances never overwrite each other or resurrect deleted notes, and persists 365-day pruning on read.
