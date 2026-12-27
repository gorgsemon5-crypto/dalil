import AppIntents
import Foundation

/// Receives Live Activity and Control Center buttons inside the app process.
@MainActor
public enum DalilActivityActions {
    public static var handler: (@MainActor (String) -> Void)?
    private static var pendingAction: String?

    public static func dispatch(_ action: String) {
        if let handler {
            handler(action)
        } else {
            pendingAction = action
        }
    }

    public static func consumePending() -> String? {
        defer { pendingAction = nil }
        return pendingAction
    }
}

/// Control Center & Lock Screen 1-tap button that opens Dalil and starts listening immediately.
public struct StartDalilControlIntent: AudioRecordingIntent, AudioPlaybackIntent, LiveActivityIntent {
    public static let title = LocalizedStringResource("intent.start.title", defaultValue: "Start Dalil")
    public static let description = IntentDescription(
        LocalizedStringResource("intent.control.description", defaultValue: "Open Dalil and start voice control.")
    )
    public static var supportedModes: IntentModes { [.background, .foreground(.dynamic)] }
    public static var allowedExecutionTargets: IntentExecutionTargets { .main }
    public static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult {
        #if !PHONE_WIDGET
        if await DalilAgent.shared.toggleFromCurrentApp() { return .result() }
        if systemContext.currentMode.canContinueInForeground { try await continueInForeground(alwaysConfirm: false) }
        DalilActivityActions.dispatch("start")
        #endif
        return .result()
    }
}

/// A Live Activity button that acts without opening Dalil, so the user stays in the current app.
/// The action is one of: listen, stop, confirm-yes, confirm-no.
public struct DalilActivityButtonIntent: LiveActivityIntent {
    public static let title = LocalizedStringResource("intent.island_button.title", defaultValue: "Dalil Island Button")
    public static let isDiscoverable = false

    @Parameter(title: "Action")
    public var action: String

    public init() {}

    public init(action: String) {
        self.action = action
    }

    @MainActor
    public func perform() async throws -> some IntentResult {
        DalilActivityActions.dispatch(action)
        return .result()
    }
}

/// The island Talk button. iOS lets an app start the microphone from the background only
/// through an `AudioRecordingIntent` while its Live Activity shows.
public struct DalilListenIntent: AudioRecordingIntent, LiveActivityIntent {
    public static let title = LocalizedStringResource("intent.talk.title", defaultValue: "Talk to Dalil")
    public static let isDiscoverable = false

    public init() {}

    @MainActor
    public func perform() async throws -> some IntentResult {
        DalilActivityActions.dispatch("listen")
        return .result()
    }
}
