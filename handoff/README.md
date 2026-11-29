# The AI handoff package — where to start

You are receiving the **SkillBridge AI** feature as a **sandbox**: a self-contained
package you can build, run and test **without** access to the SkillBridge repository, to
its database, or to any credential.

Everything you need is in this package. Everything you must not touch is named in
`TASK-BOUNDARIES.md`.

## Read in this order

| # | Document | What it answers |
|---|---|---|
| 1 | `MANIFEST.md` | **What exactly you received**, and what you did not (and why). |
| 2 | `TASK-BOUNDARIES.md` | **What you are doing, what you own, and what is prohibited.** |
| 3 | `API-CONTRACTS.md` | The three routes, the seven error codes, the order of the checks, the auth flow. |
| 4 | `INTEGRATION-DESTINATIONS.md` | **Where every file goes** in the real project, file by file. |
| 5 | `DEPENDENCY-MAP.md` | What depends on what, what is external, what the assumptions are. |
| 6 | `OWNER-DECISION-LIST.md` | The decisions that are **the owner's**, not yours. |
| 7 | `KNOWN-LIMITATIONS.md` | What is **not** proven here, and the findings that are carried forward. |
| 8 | `INTEGRATION-ROADMAP.md` | The **step-by-step** plan, with checkpoints. |
| 9 | `ACCEPTANCE-CRITERIA.md` | The validation checklist of every checkpoint. |
| 10 | `REVIEW-PLAN.md` | Who reviews what, when, and the **final owner gate**. |

The package's own documents — `README.md`, `HANDOFF.md`, `OWNER-DECISIONS.md`,
`CONTRACT-MAPPING.md` — are the reference; this folder is the **map**.

## The three commands that prove it works

```powershell
cd backend-impl
mvn -q test                 # 59 tests, 0 failures — and the same on JDK 21

cd ..\frontend-impl
npm install
npm test                    # 30 tests, 0 failures
npm run build               # the harness builds
npm run qa                  # 11 browser assertions (headless Chrome)
```

The sandbox needs **no database, no key and no network** to run all of that.

## The one sentence that matters

> The AI **reads** the caller's own rows through the shared allowlist and **answers**.
> It never writes, never sees a profile, never sends anything to the browser, and it
> never falls back from a real provider to a fake one.

## The rule of the whole engagement

> The AI must never become a dependency of a CORE flow. If the two ever collide, the
> **CORE** flow wins and the AI changes. (`integration/INTEGRATION-CHECKLIST.md`)
