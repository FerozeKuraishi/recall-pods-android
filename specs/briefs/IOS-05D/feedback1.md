# Review of the follow model, round 1

The structure is good and all eight original tests pass. Two new tests in `LibraryModelTests.swift` fail. Return the whole file again.

1. **Cancelling must set no message.** In `follow`, `CancellationError` reaches `errorText` and says the library couldn't be saved. Add `catch is CancellationError { return nil }`.
   In `refreshAll`, the loop breaks but the code still says "No new episodes." Remember that it was cancelled and return after `load()` without a message.
2. **An old error is mistaken for a new one.** `unfollow` and `setKeepLatest` never clear `message`, and then `message.isError` decides the result. A successful unfollow after any earlier error returns false.
   Move the body of `load()` into a private `func reload() async -> Bool` that returns false after setting the error, and have `load()` call it. Every action clears `message` first and uses the returned value, never `message.isError`.
   `unfollow` returns true once the store has removed the show, even if `reload()` then fails.
3. If `setKeepLatest` or `unfollow` fails in the store, `reload()` first and set the error text after it, so the reason is what stays on screen.
4. In `refreshAll`, if `reload()` fails, keep that error and return.

Keep everything else, including the comments on the public functions.
