import Foundation
import Combine
import ImageIO

final class SessionStore: ObservableObject {
    @Published private(set) var sessions: [SavedSession] = []
    @Published private(set) var customActions: [ActivityDefinition] = []
    let directory: URL
    init() {
        directory = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("ActivityHuman", isDirectory: true)
        do { try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true) } catch { }
        if let data = try? Data(contentsOf: directory.appendingPathComponent("sessions.json")), let items = try? JSONDecoder().decode([SavedSession].self, from: data) { sessions = items }
        if let data = try? Data(contentsOf: directory.appendingPathComponent("actions.json")), let items = try? JSONDecoder().decode([ActivityDefinition].self, from: data) { customActions = items }
    }
    var actions: [ActivityDefinition] { ActivityDefinition.builtIn + customActions }
    func definition(_ code: String) -> ActivityDefinition {
        if code == "Transition" { return .transition }
        if code == "Waiting" || code.isEmpty { return .waiting }
        return actions.first { $0.code == code } ?? ActivityDefinition(code:code,vi:code,en:code,sprite:"recognition")
    }
    func add(code: String, vi: String, en: String, gif: Data? = nil) throws {
        let vi = vi.trimmingCharacters(in: .whitespacesAndNewlines); let en = en.trimmingCharacters(in: .whitespacesAndNewlines)
        guard ActivityDefinition.validNewCode(code), !vi.isEmpty, !en.isEmpty,
              !actions.contains(where: { $0.code.caseInsensitiveCompare(code) == .orderedSame || $0.vi.caseInsensitiveCompare(vi) == .orderedSame || $0.en.caseInsensitiveCompare(en) == .orderedSame }) else {
            throw StoreError.invalidAction
        }
        var action = ActivityDefinition(code:code,vi:vi,en:en,sprite:"recognition")
        var gifURL: URL?
        if let gif = gif {
            guard gif.count <= 10_000_000, gif.starts(with:Data("GIF8".utf8)),
                  let source = CGImageSourceCreateWithData(gif as CFData,nil), CGImageSourceGetCount(source) > 0 else { throw StoreError.invalidGIF }
            let name = "action-" + UUID().uuidString + ".gif"
            let url = fileURL(name); try gif.write(to:url,options:.atomic); action.gifFile = name; gifURL = url
        }
        let next = customActions + [action]
        do { try JSONEncoder().encode(next).write(to: directory.appendingPathComponent("actions.json"), options: .atomic); customActions = next }
        catch { if let url = gifURL { try? FileManager.default.removeItem(at:url) }; throw error }
    }
    func save(_ session: SavedSession) throws {
        var next = sessions; next.removeAll { $0.id == session.id }; next.insert(session, at: 0)
        try JSONEncoder().encode(next).write(to: directory.appendingPathComponent("sessions.json"), options: .atomic); sessions = next
    }
    func delete(_ id: UUID) throws {
        let item = sessions.first { $0.id == id }; let next = sessions.filter { $0.id != id }
        try JSONEncoder().encode(next).write(to: directory.appendingPathComponent("sessions.json"), options: .atomic); sessions = next
        for name in [item?.localFile,item?.sdFile,item?.confidenceFile].compactMap({$0}) where !next.contains(where:{$0.localFile == name || $0.sdFile == name || $0.confidenceFile == name}) {
            try? FileManager.default.removeItem(at:fileURL(name))
        }
    }
    func fileURL(_ name: String) -> URL { directory.appendingPathComponent(URL(fileURLWithPath: name).lastPathComponent) }
    func importTXT(_ url: URL) throws -> URL {
        let accessible = url.startAccessingSecurityScopedResource(); defer { if accessible { url.stopAccessingSecurityScopedResource() } }
        let destination = fileURL("import-\(UUID().uuidString)-\(url.lastPathComponent)")
        try FileManager.default.copyItem(at: url, to: destination); return destination
    }
    var txtFiles: [URL] { ((try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil)) ?? []).filter { ["txt","csv"].contains($0.pathExtension.lowercased()) && !$0.lastPathComponent.hasPrefix("confidence-") }.sorted { $0.lastPathComponent < $1.lastPathComponent } }
    enum StoreError: LocalizedError {
        case invalidAction, invalidGIF
        var errorDescription: String? {
            switch self {
            case .invalidAction: return "Mã hoặc tên không hợp lệ/trùng; mã ASCII 1–32 ký tự / Invalid or duplicate name/code; use 1–32 ASCII characters"
            case .invalidGIF: return "Chọn file GIF hợp lệ, tối đa 10 MB / Choose a valid GIF, up to 10 MB"
            }
        }
    }
}
