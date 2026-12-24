One more small change in `app/src/main/java/app/recall/pods/ui/AppViewModel.kt` (EDIT block): the search
failure is logged without its HTTP status. Change `AppLogs.record("Search", "search_failed", e)` to
`AppLogs.record("Search", "search_failed", e, ErrorText.statusOf(e))`. Change nothing else.
