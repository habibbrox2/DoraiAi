# Bangladesh Priority

**Last verified:** 2026-12-17

Bangladesh-related information gathering and agent responses have the highest priority in the chat system prompt. The policy lives in its own file so it can be reused without touching unrelated prompt sections.

## Behavior

`BANGLADESH_PRIORITY_SECTION` is composed as the **first** instruction in `buildChatSystemPrompt`, before any work mode, soul or other policy, for both `CHAT_REMOTE` and `CHAT_LOCAL`. It instructs the agent to:

- Resolve Bangladesh-related requests with Bangladesh context first: country code `BD`, capital `Dhaka`, currency `BDT`, timezone `Asia/Dhaka`, language `bn`. It must not substitute another country.
- Gather fresh data with the key-free public-API tools before falling back to `web_search`: `get_country_info(name="Bangladesh")`, `get_weather(city=<Bangladesh city>)`, `get_public_holidays(country_code="BD", year=<year>)`, `get_exchange_rates(base="BDT")`, and `get_banglapedia_article(title=<article>, language="bn")` for Bangladesh history, culture and geography in the Bengali edition when the user asks in Bengali. `get_weather` has offline presets for ten Bangladeshi cities, so BD weather resolves without geocoding.
- Follow the app language policy for the response: natural Bengali in Bengali mode or when the user writes in Bengali, otherwise the conversation's language unless the user explicitly asks for another. Code, URLs, identifiers and numeric API values stay verbatim (per `docs/development/bengali-language-and-rendering-policy.md`).
- Never invent Bangladesh facts, dates, rates or citations; state the source and uncertainty when data is unavailable.
- Yield only to an explicit instruction from the user in the current conversation — the priority is a default, not a lock.

`isBangladeshRelated(text)` detects Bengali script or Latin-script Bangladeshi tokens (country, cities, `BDT`, `taka`). It is a detection helper for callers that need to surface Bangladesh defaults; the prompt section itself is always present.

## Key Files

| File | Purpose |
|---|---|
| `composeApp/src/commonMain/.../bangladesh/BangladeshPriority.kt` | Canonical Bangladesh context, highest-priority prompt section, detection helper |
| `composeApp/src/commonMain/.../data/ChatSystemPromptBuilder.kt` | Composes the section first in both prompt variants |
| `composeApp/src/commonTest/.../bangladesh/BangladeshPriorityTest.kt` | Canonical values, detection corpus and section content tests |
| `composeApp/src/commonTest/.../data/ChatSystemPromptBuilderTest.kt` | Golden prompts pin the section's position |
| `docs/features/tools.md` | Public APIs that supply the data the policy asks the agent to gather |
