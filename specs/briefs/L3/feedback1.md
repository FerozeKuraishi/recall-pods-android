Builds and all tests pass. One text fix in `app/src/main/java/app/recall/pods/ui/LogReportDialog.kt` (EDIT block):
the copy status claims more than Android guarantees. Replace
`"Logs copied. They are marked sensitive, so the keyboard will not suggest them."` with
`"Logs copied. They are marked sensitive, so Android hides them in the copy preview."`
Change nothing else.
