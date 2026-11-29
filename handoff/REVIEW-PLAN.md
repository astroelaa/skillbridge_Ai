# The review plan — who reviews what, when, and the final gate

## 1. The rhythm

| When | What | Who | What they get |
|---|---|---|---|
| **At every checkpoint** | the branch of that checkpoint | the **owner** | the diff, the acceptance checklist of that checkpoint, the decision notes, the evidence |
| **When a decision is needed** | a decision note | the **owner** | the decision, the options, what each costs, the default that stands until the answer |
| **When a finding blocks** | a finding note | the **owner** | what is blocked, why it cannot be resolved in the code, what the options are |
| **Before the first real answer** | the release | the **owner** + whoever owns the privacy notice | the copy, the privacy notice, the data handling |

**Alaa never merges and never deploys.** The owner merges. Alaa opens the request and
answers the review.

## 2. The checkpoints

| # | Checkpoint | The owner reviews | The merge is |
|---|---|---|---|
| **CP‑0** | the decisions | the answers and the notes | nothing to merge — the decisions are recorded |
| **CP‑1** | the one matcher | the diff (one new file, two deletions, two import lines) and the unchanged QA | merged on approval |
| **CP‑2** | the backend | the 20 classes, the one new production class, the configuration block, the environment variables | merged on approval |
| **CP‑3** | the frontend | the two modules, the wiring of the two surfaces, the three kinds of line | merged on approval |
| **CP‑4** | the tests | the moved suites, the extended browser check, the evidence that no test was weakened | merged on approval |
| **CP‑5** | the copy | the wording, the privacy notice, the release plan | merged **in the same release as the first real answer** |
| **CP‑6** | **the final gate** | everything, once more, as a whole | **the owner merges and releases** |

**A checkpoint is not passed** until its checklist holds **and** the owner has approved
it. The next step does not start before that.

## 3. What every review looks at

1. **The diff** — every changed file, against the approved destinations. A file that is
   not on the list is a finding, not a detail.
2. **The acceptance checklist** of that checkpoint, line by line, with the evidence for
   each line (a test output, a log line, a screenshot, a command).
3. **The decision notes** — the decisions that were taken, who took them, and what the
   sandbox default was.
4. **The open findings** — what is still open, and whether it blocks this checkpoint.
5. **The prohibited list** — one line: "nothing on the prohibited list was touched", or
   the exact file that was.

## 4. The reviewer's questions — the ones that catch the real mistakes

| # | Question | What a "no" means |
|---|---|---|
| 1 | Did anything **CORE** change? | the AI became a dependency of CORE → stop |
| 2 | Did any **shared infrastructure** change without approval? | the project now differs from what the sandbox was compiled against → stop |
| 3 | Is there a **migration**, a new function, a grant, or a `V42`? | the AI needed a database change it must not need → stop |
| 4 | Did the **allowlist** widen by one field? | a member's data reaches a third party that the owner did not agree to → stop |
| 5 | Is there a **fallback from the real provider to the mock** anywhere? | a broken deployment would look healthy → stop |
| 6 | Is a **key** in a file, a log, a bundle or a screenshot? | stop, and rotate the key |
| 7 | Was a **test weakened, skipped or deleted**? | the proof is gone → stop |
| 8 | Does the **public copy** still tell the truth? | a promise about privacy is broken → stop |
| 9 | Is the assistant described as **moderated**? | it is not → stop |
| 10 | Does the branch touch **more than the checkpoint**? | the checkpoints exist so that the review stays small → split the branch |

## 5. The final owner approval gate (CP‑6)

**Nothing lands in the project — no merge, no release — before this gate.** The owner
holds it, and it is not delegated.

The gate is passed when **all** of these are true:

| # | The gate |
|---|---|
| 1 | every checkpoint above was passed and reviewed |
| 2 | the final checklist of `ACCEPTANCE-CRITERIA.md` §8 (CP‑6) holds line by line |
| 3 | the decisions that are the owner's have been answered, and none was taken by Alaa |
| 4 | the findings that are still open are listed, with the owner's decision on each |
| 5 | the public copy, the privacy notice and the data handling land **with** the first real answer |
| 6 | the diff contains **no** CORE change, **no** auth change, **no** migration, **no** `V42`, **no** credential, **no** admin or dispute change, and **no** shared-infrastructure change |
| 7 | the owner has read the three promises in `KNOWN-LIMITATIONS.md` §4 and accepted them |

**The owner merges. The owner releases.** Alaa's last act is a summary of what landed
and what stayed open.

## 6. The escalation — when something is wrong

| Situation | What happens |
|---|---|
| a test fails for a reason that is **not** in `KNOWN-LIMITATIONS.md` | **stop**, write the finding note, hand it over |
| the real database's field names differ from the sandbox's | **stop** — that is check 2.7, and it changes the projection |
| the provider does not speak the OpenAI-compatible shape | **stop** — one new class implements `AiProvider`, and that is a decision (B‑1) |
| a durable quota is needed | **stop** — that is `V42`, and `V42` is reserved |
| a moderation policy is needed | **stop** — that is a decision (N‑2) with a legal dimension |
| anything on the prohibited list seems necessary | **stop** — the feature is not allowed to need it |
| the CORE workstream collides with the AI | **the CORE wins**, and the AI is re-planned |
