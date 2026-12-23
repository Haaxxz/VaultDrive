import SwiftUI

enum FileKind: String, CaseIterable, Identifiable {
    case video, photo, audio, document, archive, app, link, other
    var id: String { rawValue }
    var title: String {
        switch self {
        case .video: return "Videos"
        case .photo: return "Photos"
        case .audio: return "Audio"
        case .document: return "Documents"
        case .archive: return "Archives"
        case .app: return "Apps"
        case .link: return "Links"
        case .other: return "Other"
        }
    }
    var icon: String {
        switch self {
        case .video: return "play.rectangle.fill"
        case .photo: return "photo.fill"
        case .audio: return "music.note"
        case .document: return "doc.fill"
        case .archive: return "archivebox.fill"
        case .app: return "app.fill"
        case .link: return "link"
        case .other: return "doc.questionmark.fill"
        }
    }
    var tint: Color {
        switch self {
        case .video: return Color(red: 0.05, green: 0.55, blue: 0.90)
        case .photo: return Color(red: 0.62, green: 0.35, blue: 0.95)
        case .audio: return Color(red: 0.95, green: 0.52, blue: 0.10)
        case .document: return Color(red: 0.08, green: 0.66, blue: 0.42)
        case .archive: return Color(red: 0.55, green: 0.42, blue: 0.25)
        case .app: return Color(red: 0.20, green: 0.45, blue: 0.95)
        case .link: return Color(red: 0.10, green: 0.65, blue: 0.70)
        case .other: return .secondary
        }
    }
}

enum StorageMode: String {
    case vault, reference, source
    var badge: (String, String)? {
        switch self {
        case .vault: return ("In Vault", "checkmark.seal.fill")
        case .reference: return ("Shortcut", "link")
        case .source: return nil
        }
    }
}

struct VaultItem: Identifiable, Hashable {
    var id = UUID()
    var name: String
    var kind: FileKind
    var size: String
    var detail: String
    var dateGroup: String
    var mode: StorageMode = .source
    var owned = false
    var offline = false
    var favourite = false
    var encrypted = false
    var sourceChat: String? = nil
    var duration: String? = nil
}

struct ChatFolder: Identifiable, Hashable {
    var id = UUID()
    var name: String
    var initials: String
    var kindLabel: String
    var fileCount: String
    var totalSize: String
    var lastActivity: String
    var unread: Int = 0
    var pinned = false
    var archived = false
    var gradient: [Color]
    var items: [VaultItem]
}

struct VaultFolder: Identifiable, Hashable {
    var id = UUID()
    var name: String
    var icon: String
    var tint: Color
    var count: String
    var size: String
    var items: [VaultItem]
}

enum TransferState: String {
    case running, paused, queued, failed, done
    var label: String { rawValue.capitalized }
}

struct Transfer: Identifiable {
    var id = UUID()
    var name: String
    var directionIcon: String
    var directionLabel: String
    var state: TransferState
    var progress: Double
    var speed: String
    var eta: String
    var size: String
    var note: String? = nil
}


struct GallerySection: Identifiable, Hashable {
    var id: String { title }
    var title: String
    var items: [VaultItem]
}
