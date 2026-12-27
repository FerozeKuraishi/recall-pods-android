import Observation
import RecallRules

/// Runs one download and saves how it ended. Tests replace it.
public protocol AudioRunning: Sendable {
    func run(_ transfer: Transfer) async -> DownloadOutcome
}

extension AudioDownloader: AudioRunning {}

/// Downloads episodes one at a time while the app is open (IOS-ADR-009).
@MainActor
@Observable
public final class DownloadQueue {
    /// Failed downloads are tried again when the app opens, until they have failed this often.
    static let maxAttempts = 3
    /// How often the screens see the bytes of a running download. The downloader saves them about as often.
    static let progressEvery: Duration = .seconds(1)

    /// Every download that isn't finished, in the order they were asked for.
    public private(set) var transfers: [Transfer] = []
    public private(set) var wifiOnly = true
    /// Episodes that are waiting for or receiving their audio. Cancelled ones aren't listed.
    public private(set) var unfinished: [DownloadItem] = []
    /// Episodes whose audio is on the phone, newest first.
    public private(set) var saved: [DownloadItem] = []
    /// Why an episode's last try failed, by episode ID. Forgotten when the app closes.
    public private(set) var problems: [Int64: DownloadProblem] = [:]

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let files: MediaFiles
    @ObservationIgnored private let gate: NetworkGate
    @ObservationIgnored private let runner: any AudioRunning
    @ObservationIgnored private let now: @Sendable () -> Int64
    @ObservationIgnored private let onFinish: @MainActor () async -> Void

    @ObservationIgnored private var isActive = false
    @ObservationIgnored private var isRecovered = false
    @ObservationIgnored private var isRecovering = false
    @ObservationIgnored private var worker: Task<Void, Never>?
    @ObservationIgnored private var current: Int64?
    @ObservationIgnored private var lookAgain = false

    /// `onFinish` runs after each finished or removed download, so the screens can read the library again.
    public init(store: LibraryStore, files: MediaFiles, gate: NetworkGate, runner: any AudioRunning,
                now: @escaping @Sendable () -> Int64, onFinish: @escaping @MainActor () async -> Void) {
        self.store = store
        self.files = files
        self.gate = gate
        self.runner = runner
        self.now = now
        self.onFinish = onFinish
    }

    // MARK: - Private helpers

    private func refresh() async {
        guard let all = try? await store.transfers(), let items = try? await store.downloadItems(files) else { return }
        transfers = all
        unfinished = items.filter { $0.transfer != nil && $0.transfer?.phase != .cancelled }
        saved = items.filter { $0.transfer == nil }
    }

    private func showProgress() -> Task<Void, Never> {
        Task {
            while (try? await Task.sleep(for: Self.progressEvery)) != nil { await refresh() }
        }
    }

    private func startWorker() {
        guard isActive && isRecovered else { return }
        if worker != nil {
            lookAgain = true
            return
        }
        worker = Task { await work() }
    }

    private func work() async {
        while true {
            lookAgain = false
            guard isActive, !Task.isCancelled else { break }
            let all = (try? await store.transfers()) ?? []
            guard let next = all.first(where: { $0.phase == .queued }) else {
                if lookAgain { continue }
                break
            }
            current = next.episodeId
            problems[next.episodeId] = nil
            let progress = showProgress()
            let outcome = await runner.run(next)
            progress.cancel()
            await progress.value
            current = nil
            switch outcome {
            case .failed(let p):
                problems[next.episodeId] = p
            case .finished:
                await onFinish()
            case .waiting, .stopped:
                break
            }
            await refresh()
            // Still queued means the result couldn't be saved. Trying again at once would never end.
            if !lookAgain, transfers.contains(where: { $0.generation == next.generation && $0.phase == .queued }) { break }
        }
        current = nil
        worker = nil
    }

    private func stopWorker() async {
        worker?.cancel()
        await worker?.value
    }

    /// Marked as downloading, but nothing is working on it.
    static func isInterrupted(_ transfer: Transfer, running: Int64?) -> Bool {
        transfer.phase == .downloading && running != transfer.episodeId
    }

    private func requeue(failed: Bool) async {
        let all = (try? await store.transfers()) ?? []
        for t in all {
            switch t.phase {
            case .waiting:
                _ = try? await store.queueDownload(t.episodeId)
            case .downloading:
                if Self.isInterrupted(t, running: current) {
                    // A download that was just stopped. Queueing again needs it to be waiting first.
                    _ = try? await store.wait(t.generation, for: .appClosed)
                    _ = try? await store.queueDownload(t.episodeId)
                }
            case .failed:
                if failed && t.attempts < Self.maxAttempts {
                    _ = try? await store.queueDownload(t.episodeId)
                }
            default:
                break
            }
        }
    }

    private func queueWanted() async {
        let ids = (try? await store.wantedDownloads(now: now())) ?? []
        for id in ids {
            _ = try? await store.queueDownload(id)
        }
    }

    // MARK: - Public

    /// The app came to the front. The first call also recovers interrupted downloads.
    public func activate() async {
        isActive = true
        if !isRecovered {
            guard !isRecovering else { return } // the first call goes on to start the downloads
            isRecovering = true
            defer { isRecovering = false }
            do {
                wifiOnly = try await store.wifiOnly()
                gate.set(wifiOnly: wifiOnly)
                try await store.reconcile(files, now: now())
            } catch { return } // tried again the next time the app opens
            isRecovered = true
        }
        await requeue(failed: true)
        await queueWanted()
        await refresh()
        startWorker()
    }

    /// The app is leaving the front. Returns once nothing is downloading.
    public func deactivate() async {
        isActive = false
        await stopWorker()
        if !isActive {
            let all = (try? await store.transfers()) ?? []
            for t in all where t.phase == .queued || t.phase == .downloading {
                _ = try? await store.wait(t.generation, for: .appClosed)
            }
        }
        // The listener may have come back meanwhile.
        if isActive { await requeue(failed: false) }
        await refresh()
        startWorker()
    }

    public func networkChanged(_ facts: NetworkFacts?) async {
        let before = gate.decision
        gate.set(facts: facts)
        guard gate.decision != before else { return }
        await restart()
    }

    public func setWifiOnly(_ on: Bool) async {
        guard (try? await store.setWifiOnly(on)) != nil else { return }
        wifiOnly = on
        let before = gate.decision
        gate.set(wifiOnly: on)
        guard gate.decision != before else { return }
        await restart()
    }

    private func restart() async {
        guard isActive && isRecovered else { return }
        await stopWorker()
        await requeue(failed: false)
        await refresh()
        startWorker()
    }

    /// Call after following, unfollowing, refreshing or changing how many episodes a show keeps.
    public func libraryChanged() async {
        guard isActive && isRecovered else { return }
        if let id = current {
            let all = (try? await store.transfers()) ?? []
            if !all.contains(where: { $0.episodeId == id }) {
                await stopWorker()
            }
        }
        await queueWanted()
        await refresh()
        startWorker()
    }

    /// The listener asked for this episode.
    public func download(_ episodeId: Int64) async {
        _ = try? await store.queueDownload(episodeId)
        await refresh()
        startWorker()
    }

    /// The listener cancelled this episode. It isn't downloaded again unless they ask.
    public func cancel(_ episodeId: Int64) async {
        let wasCurrent = current == episodeId
        _ = try? await store.cancelDownload(episodeId)
        if wasCurrent {
            await stopWorker()
        }
        problems[episodeId] = nil
        await refresh()
        startWorker()
    }

    /// Deletes an episode's audio. False when the file is still there.
    public func remove(_ episodeId: Int64) async -> Bool {
        let removed = (try? await store.removeDownload(episodeId, files: files)) != nil
        await refresh()
        await onFinish()
        return removed
    }

    /// Cancels a show's downloads and deletes its audio. Returns how many files are still there.
    public func clear(showId: Int64) async -> Int {
        let ids = Set(((try? await store.episodes(showId: showId)) ?? []).map(\.id))
        for id in ids { _ = try? await store.cancelDownload(id) }
        if let current, ids.contains(current) { await stopWorker() }
        // Read again: the last download may have finished just before it was cancelled.
        var left = 0
        for episode in (try? await store.episodes(showId: showId)) ?? [] where episode.downloaded {
            if (try? await store.removeDownload(episode.id, files: files)) == nil { left += 1 }
        }
        await refresh()
        await onFinish()
        startWorker()
        return left
    }

    // MARK: - For the screens

    public func status(of episodeId: Int64) -> DownloadStatus {
        DownloadStatus(transfer: transfers.first { $0.episodeId == episodeId },
                       isSaved: saved.contains { $0.id == episodeId }, problem: problems[episodeId])
    }

    /// Bytes received or saved so far.
    public func bytes(of episodeId: Int64) -> Int64 {
        (saved + unfinished).first { $0.id == episodeId }?.bytes ?? 0
    }
}
