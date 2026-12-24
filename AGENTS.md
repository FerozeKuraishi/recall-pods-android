# Working on Recall Pods

Read [specs/module-context.okf.md](specs/module-context.okf.md) first. It has the package map and the rules that must not break.

## Before changing code
1. Find the requirement in [specs/product-spec.okf.md](specs/product-spec.okf.md) and the decision in [specs/decisions/](specs/decisions/).
2. Add or update a work unit in [specs/build-plan.okf.md](specs/build-plan.okf.md) and commit it before the code.
3. Write a failing test, see it fail for the right reason, and commit it. Then write the code. See the [TDD plan](specs/tdd-plan.okf.md).
4. Work on a branch. Other people and agents may be editing this repository, so stage only your own files.

## Checks
```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain
node scripts/validate_okf.mjs --root specs
git diff --check
```
JDK 17 and Android SDK 37 are required. On Windows, `scripts/run-local.ps1` finds both, then builds and launches the app.

## Rules
- Never log titles, links, search text, prompts, server addresses or exception messages. Use an event code.
- Test with made-up feeds (`node scripts/ux-fixture.cjs`). Don't send test searches to Apple or download model weights without approval.
- Never commit keys, `local.properties` or keystores.
- Say what you did not test.

## Using a local model
Write a brief in `specs/briefs/<ticket>/`, run [scripts/qwen/run_ticket.py](scripts/qwen/run_ticket.py), then review the diff, build and test it. Write the test in its own brief first, and don't let the model change it while writing the code. Earlier briefs are in [specs/briefs/](specs/briefs/README.md).
