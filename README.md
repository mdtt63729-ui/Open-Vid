# OpenVid

Android app built with Kotlin, Jetpack Compose and Material 3. Open the `OpenVid` folder in Android Studio (Ladybug or newer), sync Gradle, and run on a device/emulator (minSdk 24).

## AI providers

OpenVid includes two provider adapters:

- **Gemini** — Gemini `streamGenerateContent` SSE, function calling, Google Search grounding, provider Code Execution, thought summaries, and inline image/PDF/video/audio attachments (subject to the selected model's support and request-size limits).
- **OpenAI-compatible Chat Completions** — OpenAI-style `/v1/chat/completions` SSE, streamed function/tool calls, text, and image input. The Base URL may be the server root, `/v1`, or the full `/chat/completions` endpoint. API key is optional for local/open endpoints. Tool calling and vision still depend on the selected server/model.

OpenAI-compatible does **not** mean every provider-specific feature is interchangeable: generic web search, provider sandbox code execution, thought summaries, and non-image media are not advertised by this adapter. For endpoints that implement only the Responses API (not Chat Completions), this adapter is not compatible.

## Configure

Open the drawer -> AI settings. Select the provider, enter the model ID, add the API key if required, and for OpenAI-compatible providers enter the Base URL. Use **Test connection** before saving. The test uses the currently edited Base URL and model rather than a previously saved endpoint.

API keys are stored encrypted with Android Keystore and are never logged. Never embed a private API key in a public APK.

## Agent activity

Package `com.openvid.ai`: core (events/state), engine (reducer, event manager, task manager, summary, thinking status), provider (Gemini + OpenAI-compatible SSE), tools (calculator, file reader), data (Room activity history).

Local tools are exposed through provider function calling when supported and when provider-side search/code modes are not selected. Activity items reflect events actually reported by the provider or local tool runner; they are not fabricated progress steps.

## Fetch models from API

Open AI settings, choose **Gemini** or **OpenAI-compatible**, enter the API key (and the custom API base URL for OpenAI-compatible services), then tap **Fetch models**. The app retrieves the provider's available model IDs. Tap a model to select it, then tap **Save**. Gemini discovery filters to models advertising `generateContent`; OpenAI-compatible discovery reads `/models` and follows cursor pagination when provided. Non-OpenAI-compatible APIs with a different model-list schema or authentication method are not automatically supported.
