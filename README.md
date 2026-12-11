# Open-Vid (Compose UI)
1. Open this folder in Android Studio (Ladybug or newer). It will download Gradle 8.9 and sync.
2. Run on a device/emulator (minSdk 24).
- Real AI backend: implement `AiClient` in Model.kt (emit text chunks) and use it in ChatViewModel.
- Custom font: add a .ttf to res/font and set `AppType.serif` in Theme.kt.
- User name: `ChatViewModel.userName`.

## Local Agent Activity Engine (LAAE)
Package `com.openvid.ai`: core (events/state), engine (reducer, event manager, task manager, summary, thinking status),
provider (Gemini + OpenAI-compatible, SSE streaming, encrypted key store), tools (calculator, file reader), data (Room history).
- Open the drawer -> AI settings, paste your own API key, Save.
- UI hooks for the Summary/Timeline: `AgentActivityViewModel` (`state(requestId)`, `summary(requestId)`, `toggle`, `history`),
  `Message.requestId`, `AgentRequestState.thinkingStatus`.

## Security note
API keys are entered by the user and stored encrypted (Android Keystore). They are never logged or shown.
A key embedded in a public app can be extracted: for public distribution keep it user-supplied or put a credential service in front.

## Added in the second pass
Code execution (Gemini sandbox, provider-reported), tools: calculator, read_file, list_attachments, analyze_document, compare_texts;
interrupted-request recovery, history restore (Room), detail sheet (long-press an activity), dynamic colors toggle, unit tests (`./gradlew test`).
Not implemented on purpose: local code execution (no safe on-device interpreter), local web-search tool (Gemini grounding is used instead).
