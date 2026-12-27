#if canImport(SQLite3)
import SQLite3
#else
import CSQLite
#endif

/// The few SQLite calls the library needs. Values are always bound, never pasted into SQL.
final class Database {
    enum Value {
        case int(Int64), double(Double), text(String), null
        static func optional(_ text: String?) -> Value { text.map(Value.text) ?? .null }
    }

    struct Row {
        fileprivate let statement: OpaquePointer
        func int(_ column: Int32) -> Int64 { sqlite3_column_int64(statement, column) }
        func optionalInt(_ column: Int32) -> Int64? { sqlite3_column_type(statement, column) == SQLITE_NULL ? nil : int(column) }
        func double(_ column: Int32) -> Double { sqlite3_column_double(statement, column) }
        func text(_ column: Int32) -> String { optionalText(column) ?? "" }
        func optionalText(_ column: Int32) -> String? {
            guard let start = sqlite3_column_text(statement, column) else { return nil }
            let bytes = UnsafeBufferPointer(start: start, count: Int(sqlite3_column_bytes(statement, column)))
            return String(decoding: bytes, as: UTF8.self)
        }
    }

    static let full = SQLITE_FULL
    private let handle: OpaquePointer

    init(path: String) throws {
        var opened: OpaquePointer?
        let code = sqlite3_open_v2(path, &opened, SQLITE_OPEN_READWRITE | SQLITE_OPEN_CREATE, nil)
        guard code == SQLITE_OK, let opened else {
            sqlite3_close_v2(opened)
            throw LibraryError.database(code)
        }
        handle = opened
    }

    deinit { sqlite3_close_v2(handle) }

    func run(_ sql: String, _ values: [Value] = []) throws { _ = try rows(sql, values) { _ in } }

    /// The first column of the first row, or 0.
    func number(_ sql: String, _ values: [Value] = []) throws -> Int64 { try rows(sql, values) { $0.int(0) }.first ?? 0 }

    func rows<T>(_ sql: String, _ values: [Value] = [], _ read: (Row) -> T) throws -> [T] {
        var prepared: OpaquePointer?
        let code = sqlite3_prepare_v2(handle, sql, -1, &prepared, nil)
        guard code == SQLITE_OK, let statement = prepared else { throw LibraryError.database(code) }
        defer { sqlite3_finalize(statement) }
        for (index, value) in values.enumerated() { try bind(value, to: statement, at: Int32(index + 1)) }
        var found: [T] = []
        while true {
            switch sqlite3_step(statement) {
            case SQLITE_ROW: found.append(read(Row(statement: statement)))
            case SQLITE_DONE: return found
            case let failure: throw LibraryError.database(failure)
            }
        }
    }

    /// Saves everything in `body`, or nothing if it throws.
    func transaction<T>(_ body: () throws -> T) throws -> T {
        try run("BEGIN IMMEDIATE")
        do {
            let result = try body()
            try run("COMMIT")
            return result
        } catch {
            try? run("ROLLBACK") // fails only when SQLite has already rolled back
            throw error
        }
    }

    private func bind(_ value: Value, to statement: OpaquePointer, at index: Int32) throws {
        let code: Int32
        switch value {
        case .int(let number): code = sqlite3_bind_int64(statement, index, number)
        case .double(let number): code = sqlite3_bind_double(statement, index, number)
        case .null: code = sqlite3_bind_null(statement, index)
        case .text(var text):
            let copyNow = unsafeBitCast(-1, to: sqlite3_destructor_type.self) // SQLITE_TRANSIENT, a macro Swift can't import
            code = text.withUTF8 { bytes in
                bytes.withMemoryRebound(to: CChar.self) {
                    // An empty string can have no address, which SQLite would store as NULL.
                    $0.baseAddress.map { sqlite3_bind_text(statement, index, $0, Int32(bytes.count), copyNow) }
                        ?? sqlite3_bind_text(statement, index, "", 0, copyNow)
                }
            }
        }
        guard code == SQLITE_OK else { throw LibraryError.database(code) }
    }
}
