enum TapOutcome {
    case worked, workedOnRepeat, ignoredTwice
    /// No effect was seen, but the control went away, so the tap wasn't ignored.
    case controlGone
}

/// Repeats a tap once if it had no effect. The caller records every repeat (IOS-TD-11).
/// - Parameter worked: waits for the tap's effect.
func tapOnceOrTwice(tap: () -> Void, worked: () -> Bool, stillThere: () -> Bool) -> TapOutcome {
    tap()
    if worked() { return .worked }
    guard stillThere() else { return .controlGone }
    tap()
    return worked() ? .workedOnRepeat : .ignoredTwice
}
