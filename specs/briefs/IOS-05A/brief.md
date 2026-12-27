# IOS-05A, step 3 · Feed parser in Swift

Replace one file: `ios/RecallLibrary/Sources/RecallLibrary/FeedParser.swift`. Return it as a complete FILE block. Don't change any other file.
Android's `FeedParser.kt` below is the behavior to match. The tests and `contracts/v1/feed.json` are read-only.

- Keep `NotAPodcastFeed` and `public static func parse(_ data: Data) throws -> ParsedFeed`. Everything else is private or internal.
- Imports: `Foundation`, then `#if canImport(FoundationXML)` / `import FoundationXML` / `#endif`. No other imports.
- Use `XMLParser` with a private `final class ... : NSObject, XMLParserDelegate`. Leave `shouldProcessNamespaces` false so element names keep prefixes like `itunes:image`. Leave `shouldResolveExternalEntities` false.
- Collect text in both `parser(_:foundCharacters:)` and `parser(_:foundCDATA:)`. CDATA is UTF-8 data.
- Before parsing, drop a leading UTF-8 byte order mark (EF BB BF) and leading spaces, tabs and newlines from the data, in any order.
- If the data is empty, if `XMLParser.parse()` returns false, or if there is no title and no episode, throw `NotAPodcastFeed`. Never expose the parser's own error: it can contain feed text.
- Same rules as Android for channel title, author, artwork, enclosure choice, GUID fallback, "Untitled", first transcript, and preferring `content:encoded` over `description`. Items without audio are skipped.
- Dates: create the `DateFormatter`s once per parse and keep them in the delegate, because making them is slow. Locale `en_US_POSIX`, time zone UTC.
  First drop a weekday: everything up to and including the first comma. Then try `d MMM yyyy HH:mm:ss Z`, `d MMM yyyy HH:mm:ss zzz`, `d MMM yyyy HH:mm Z`, `yyyy-MM-dd'T'HH:mm:ssZ`, `yyyy-MM-dd'T'HH:mm:ssXXXXX`.
  Return milliseconds since 1970 as `Int64`, rounded. Unknown is 0.
- Duration: `Double` parts split on ":", keeping empty parts, 1 to 3 parts, otherwise 0. `Int(someDouble)` crashes on NaN, infinity and huge values, so return 0 unless the total is finite and in `0..<1_000_000_000`.
- HTML to text: the same steps in the same order as Android's `stripHtml`, with `replacingOccurrences(of:with:options: .regularExpression)`. Then trim whitespace and newlines.
- No force unwraps, no `try!`, no print or logging.
