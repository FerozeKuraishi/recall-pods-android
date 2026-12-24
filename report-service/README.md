# Report service

Receives the reports people send about AI responses in Recall Pods. It is one Cloudflare Worker with a D1 database.
The reasons are in [`POD-ADR-010`](../specs/decisions/adr-010-report-service.okf.md).

| | |
| :--- | :--- |
| Accepts | `POST /report` with six text fields and a UUID in `Idempotency-Key` |
| Answers | 202 once the report is saved. A repeat with the same id replaces the first copy |
| Refuses | 400, 404, 405, 413, 415 for a bad request, 429 above about 10 a minute from one sender, 503 above 500 new reports a day |
| Keeps | The report, its id and the date, for 90 days. No internet address and no request logs |

There is no address that returns reports. You read them with your own Cloudflare login.

## Test it

You need Node 24. No Cloudflare account is used.

```sh
npm ci
npm test
```

To check it with the app's own sending code, start it in one terminal:

```sh
npx wrangler d1 migrations apply recall-pods-reports --local
npx wrangler dev --port 8799
```

Then, from the repository root in another terminal:

```sh
RECALL_LOCAL_REPORT_URL=http://127.0.0.1:8799/report ./gradlew :app:testDebugUnitTest --tests '*ReportServiceTest' --rerun
cd report-service && npm run reports -- list --local
```

## Put it online

```sh
npx wrangler login
npx wrangler d1 create recall-pods-reports      # copy database_id into wrangler.jsonc; it isn't a secret
npx wrangler d1 migrations apply recall-pods-reports --remote
npx wrangler deploy
```

Send a made-up report, read it, and delete it. Then set `RECALL_REPORT_URL` to the address with `/report` at the end,
in your user-level `~/.gradle/gradle.properties`.

## Read and delete reports

```sh
npm run reports -- list
npm run reports -- delete <report id>
```

The app doesn't show people their report's id. If someone asks you to delete one, ask for the day and some of its text.
Cloudflare can restore the database for 7 days on the free plan and 30 on the paid plan, so a deleted report can stay in a backup that long.
