# LiftLog — Claude notes

## Before a PR

```
./gradlew verifyRoborazziDebug   # unit tests, migrations, and screens against their reference images
./gradlew recordRoborazziDebug   # after an intended visual change: rewrites app/src/test/screenshots
```

- Look at every changed image before committing it. The screens are drawn at 360dp, dark theme, by
  Robolectric: close to the phone, but not its dynamic colours, gestures or keyboard.
- A new database version needs its `app/schemas/**/N.json` committed and a test in `MigrationTest`
  that starts from the previous version with real rows.
- `LIFTLOG_EXPORT=/path/to/export.json` runs the tests on a real log (the reference images are then
  skipped). This repo is public: never commit an export, or anything made from one.

## After every push to `main`

`.github/workflows/build.yml` tests every PR and every push to `main`. On `main`, once the tests
pass, its `release` job builds the signed APK and republishes it to the rolling `latest` GitHub
Release (the link in the README). So a push to `main` (a direct push, or merging a PR) *is* the
release step, not just a commit.

Before considering a change on this repo done, after it lands on `main`:

1. Find the workflow run for that commit: `actions_list` with
   `method: list_workflow_runs`, `branch: "main"` (or filter by the commit
   sha) for workflow `Build APK`.
2. Confirm `conclusion: "success"` (both the `test` and the `release` job). If it's `failure` or still running,
   that's not done yet — check the logs (`get_job_logs`) and fix it before
   telling the user the release is updated.
3. Only then tell the user the APK/release is up to date.

Don't assume the build succeeded just because the push/merge itself
succeeded — verify the actual workflow run.
