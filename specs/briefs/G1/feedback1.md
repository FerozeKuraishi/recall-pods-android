# Review of round 1

Your EDIT blocks to `ai/Features.kt` were applied and are now in the file you receive. Two things remain.

## 1. Write the two new files in full (required)
The ticket's sections 1 and 4 are the specification for `ai/PromptBudget.kt` and
`app/src/test/java/app/recall/pods/PromptBudgetTest.kt`. You must implement them yourself as complete FILE
blocks: every function body in `PromptBudget` and every test listed in section 4. Do not leave any file
empty or partial. Your last output put stray text into PromptBudget.kt; that file has been removed, so
create it from scratch.

## 2. Fix a silent bug in Features.kt (EDIT blocks)
In Kotlin a line that starts with `-` or `+` after a complete expression is a NEW statement (a unary
minus/plus whose value is thrown away), not a continuation. It compiles, but the sum stops at the first line.
This happens in three places you wrote, which are outside parentheses:
- `mergePrompt`: `val available = contextTokens - ... FORMAT_TOKENS` followed by lines starting with `- PromptBudget...`
- `planPrompt`: `val available = ...` followed by a line starting with `- PromptBudget.estimateTokens(SYSTEM)...`
- `planPrompt`: `val headers = (0 until k).sumOf { ... }` followed by a line starting with `+ PromptBudget.estimateTokens("\n\n")...`
Fix each by wrapping the whole right-hand side in parentheses, or by ending each line with the operator
instead of starting the next line with it. (`windowTokensFor` is already inside parentheses and is fine.)

Also in `planPrompt`, the lambda `{ (title, text) -> ... }` does not use `title`; write `{ (_, text) -> ... }`.
Change nothing else in Features.kt.
