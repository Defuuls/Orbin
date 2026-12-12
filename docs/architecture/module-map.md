# Module map

Use this as the first stop when answering “where does this behavior live?”. The goal is to make a
large repository locally understandable without tracing the whole dependency graph.

| Module | Owns | Start here when… |
| --- | --- | --- |
| `app` | application lifecycle, navigation, DI aggregation | a route, top-level shell or process concern is wrong |
| `app-ios` | the iOS app: provider wiring, navigation/loading state, screen adapters (see [docs/ios.md](../ios.md)) | something is wrong only on iOS |
| `ui` | the new design system and, later, every screen (Compose Multiplatform; depends only on `:presentation` and `:domain`) | tokens, theme, or a new screen changes |
| `ui-next` | the previous reader, still shipping until it is removed | a bug in the screens that are still installed |
| `feature:home` | subscribed feed state/adapters | feed loading, ordering or read-state presentation changes |
| `feature:board` | board catalog state/adapters | a board/catalog interaction changes |
| `feature:thread` | thread reader state/adapters | reading, watch, save/export, scrolling or thread actions change |
| `feature:gallery` | gallery + all-media experiences | media browsing/selection behavior changes |
| `feature:settings` | settings/backup UI and adapters | a preference or backup surface changes |
| `feature:search` | search state/adapters over `ui-next`'s search screen; matching is `core:model`'s `matchesSearch` | search UX or results behavior changes |
| `feature:history` | history presentation | history interactions change |
| `feature:downloads` | download management UI | download queue presentation changes |
| `feature:onboarding` | first-run flow | onboarding/recovery entry changes |
| `domain` | repository contracts and use cases | business rules need changing without Android/network details |
| `data` | Android-specific repository/database wiring and worker orchestration | Android database encryption, WorkManager or Hilt bindings change |
| `core:data` | shared repository implementations, settings stores, thread archiver and update/whats-new stores (KMP, shared with iOS) | caching, persistence or provider-to-domain flow changes |
| `core:graph` | shared dependency graph (`SharedGraph`, `orbinProviders`) consumed only by `:app` and `:app-ios` | cross-platform dependency wiring or registered provider list changes |
| `core:network` | shared HTTP request policy, HTTPS-only enforcement and POWBlock solver (KMP, Ktor) | shared request headers, cache policy or POWBlock handling changes |
| `storage` | the Room schema, DAOs and database-only repositories, and board preferences (DataStore), shared with iOS | a table, query, migration, bookmark/history rule or followed-board rule changes |
| `network` | shared OkHttp client, the Ktor client on top of it, connectivity | HTTP policy, DoH, caching or connectivity changes |
| `media` | Coil/Media3/download mechanics | actual image/video loading or playback changes |
| `playback` | the clean-room video playback core: state machine, fail clocks, player pool, 429 countdown, preload set (pure Kotlin, shared with iOS; depends on no project) | a playback rule from [the spec](../media/video-playback-spec.md) changes |
| `playback-android` | the clean-room ExoPlayer engine the `playback` core drives, and the video disk cache and downloads behind the loopback server (depends only on `:playback`, never on `:media`) | how a real Android player reports to the core, buffers or is torn down; what the video cache keeps, evicts or retries |
| `provider:api` | provider SPI, capabilities, contract + diagnostics | cross-engine behavior or provider guarantees change |
| `provider:vichan` | Vichan protocol adapter (KMP, Ktor) | Vichan JSON/HTML quirks change |
| `provider:lynxchan` | LynxChan protocol adapter (KMP, Ktor) | LynxChan JSON/HTML quirks change |
| `core:model` | immutable domain entities and pure sorting/filtering | a concept or pure rule belongs everywhere |
| `core:common` | result types and connectivity contracts, shared with iOS | a platform-neutral primitive changes |
| `core:common-android` | dispatcher qualifiers + Hilt module, external links, app-lock signal | Android-side cross-cutting infrastructure changes |
| `core:designsystem` | reusable visual tokens/components (Compose Multiplatform, shared with iOS) | shared Material styling changes |
| `core:ui` | shared domain-aware Compose primitives (Compose Multiplatform, shared with iOS) | reusable rendering such as parsed post comments changes |
| `core:testing` | fakes, fixtures and test helpers | multiple modules need the same test setup |
| `benchmark` | baseline profile/performance journeys | startup/scroll performance is being measured |
| `build-logic` | Gradle convention plugins | module build defaults need changing |

## Feature reading order

When entering a feature for the first time, read in this order:

1. the `Next*Screen`/route adapter that binds state to `ui-next`;
2. its ViewModel and UI state;
3. presentation-index/mapping helpers;
4. the domain use case/repository contract it calls;
5. the data implementation only if the question is persistence/network related.

This direction follows the user action inward and avoids opening infrastructure before you know
which contract the feature actually consumes.

## Change placement test

Before adding a dependency, ask:

- Is the behavior pure and shared? Put it in `core:model` or `domain`.
- Is it engine-specific? Put it in `provider:*` behind `provider:api`.
- Is it storage/network/media mechanics? Put it in the corresponding infrastructure module.
- Is it state for one screen/flow? Keep it in that feature.
- Is it only how plain presentation data looks? Keep it in `ui-next`.

Feature-to-feature calls are never the answer; extract the shared contract inward instead.
