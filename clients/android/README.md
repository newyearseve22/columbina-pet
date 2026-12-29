# Android Plus 1.18.8 (fork only)
This branch uses cn.moon.pet.columbina.plus (30 / 1.18-plus.8), not the upstream identity. Use the upstream demo assets for public builds. This source checkout does not include the private signing key or reproduce the privately signed APK. Do not overwrite the shared release metadata.

## Optional 18+ text chat (1.18.7–8)

The confirmation dialog includes a model suggestion, not a provider change or a guarantee. Short actions in parentheses are optional. One model-supplied interaction label and phase can accompany the next private-mode text request for up to 15 minutes in memory. This is context, not consent. Disabling the mode or deleting a chat message clears the cue, not the remaining chat history.

## Image follow-ups (1.18.6)

Enable recent image memory in AI settings. Numbered notes support comparisons and follow-up questions across ordinary and optional intimate text chats. The model must return usable notes; a missing detail is not inferred. Exact transcription is kept separate. Screenshots default to JPEG at quality 85 with a 1600 px longest edge; full size is optional. Album imports retain their existing sizing.

Optional manual review keeps the latest batch in process memory for at most ten minutes and 18 messages, subject to memory limits. Select an image under + and confirm before sending it again. Diagnostics can contain observations. Clear chat to remove stored records.

# Columbina Android

Native Java Android app. JDK 21, Gradle 8.9, Android Gradle Plugin 8.7.3, compile SDK 36, target SDK 35, minimum SDK 33 (Android 13). Install Node.js 24 for shared art staging. Use Android Studio or run gradlew.bat :app:assembleDebug. The debug package has the .test suffix. Use a release build for personal data.

A saved Plus card overrides the local config/persona.txt or staged profile. Reset to default and save to use the original provider again. See the file overrides below. Diagnostics hides the system prompt for all protocols, including previously stored requests on export. The AI service still receives the full prompt. Local assets and traffic to a user-selected endpoint are not a secrecy boundary.

- Main and Design implement the chat, settings, memory editor and character display.
- Moon handles SQLite, preferences, memory selection and Android Keystore.
- Conversation shuffles independent writing cues and local replies. Voice implements conversational style, response segmentation and context filtering. It uses only the current app profile and local memory.
- AiSettings offers editable model IDs with provider-specific dropdowns. Custom endpoints use manual entry only. Model menus are ordered by recency and usage together. The text and image connection tests use the current unsaved form. Each sends one request which may incur a charge. An empty key reuses the saved key only for an identical address. Image tests use a generated blue square. Success indicates a nonempty text response. Image understanding is unverified. Probes do not use the character card, memory, chat history, or the saved conversation session.
- AiSettings contains the preset catalog and custom endpoint editor. ApiFormat maps text and image requests to Chat Completions, Responses, Anthropic Messages, or Gemini generateContent. Brain handles HTTPS and weather lookup.
- Main uses the system photo picker and a content URI. It handles up to six ordered photos. Multi-selection uses a 1536 px edge and single selection a 2048 px edge. Photos upload only on Send. Photo entries store the caption and response only. Screen captures keep their original resolution.
- Diagnostics stores per-reply request and response details locally with image payloads and authentication removed. Users can disable it, clear it separately and export a UTF-8 chat log via the Storage Access Framework. ApiErrors recognizes explicit provider refusals, including HTTP 200 responses with blocked content. Chinese summaries link to sanitized server details. Error details are part of the failed chat entry even when diagnostic recording is disabled. Deleting the entry or clearing diagnostics removes those details. Test failures are shown only in the settings page.
- PetService and Boot implement overlays and reminders.
- Look and Capture handle timed consent and on-demand single-frame captures.
- The optional debug source set contains an isolated smoke test. It is not included in release builds.

To sign a release with your own existing key, set MOON_STORE and MOON_PASS for the Gradle process. The expected alias is moon. Updates require the same application ID and signing certificate.

Screen observation uses a foreground MediaProjection session for a configurable short window. It attaches an ImageReader only for an explicit capture, detaches it before preview, and uploads only after Send. Preview expires after three minutes or on session closure. It does not write screenshots to disk. A local art pack can supply the optional reference image. See ../README.md.


## 本机资料

三端共用的人设包、可选剧情库和导入位置见 [跨端指南](../README.md)。配置变更后重新启动应用。调试包带有使用虚构数据的记忆导入导出测试。

## Plus changes

Android only. The editor sends the active card to the configured provider. Optional image notes support follow-up questions without resending old pictures. Native search and Tavily are alternatives; search requests may send a query to a separate provider. Keep real keys and personal assets outside source control.

For offline tests run PowerShell 7 with a JDK on PATH:
    ./offline/check.ps1 -AndroidJar <path-to-android.jar> -JsonJar <path-to-org.json-runtime-jar>
The isolated test doubles are outside app/src. Use the regular Gradle build for the application.

### Optional 18+ replies

Disabled by default. Confirmation enables a separate 18-message context for manual text, without search or automatic learning. Images and proactive messages use the ordinary path. Turning this off hides rather than erases local entries. Diagnostics, overlays and manual exports are not privacy boundaries.
