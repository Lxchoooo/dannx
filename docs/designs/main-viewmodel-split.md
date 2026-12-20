# MainViewModel Split

*   **Status:** in progress — slices 1 (appearance), 2 (favorites),
    3 (wallpaper actions), 4 (collections) and 5 (feed) merged; only the
    studio remains
*   **Date:** 2026-11-16 (last updated 2026-12-20)

---

## Why

`MainViewModel` is still the largest class in the project (thousands of lines
and over a hundred functions) even after five slices. It owns the feed, detail, collections, favorites, wallpaper
actions, studio/admin and appearance concerns at once, which makes every
change riskier than it should be and slows down reviews.

The class also drives the whole UI state, so an abrupt rewrite would risk
visual regressions everywhere. The plan is therefore gradual: extract one
cohesive block at a time into a controller class, keep the public API of
`MainViewModel` identical, and let the existing unit tests
(`MainViewModelTest`) pass without changes. Screenshot tests cover the
visible surface.

## Constraints

*   **Public API unchanged:** screens call `viewModel::setThemeMode` and
    friends; each extracted method stays as a one-line delegate.
*   **State stays in `MainViewModel`:** the controllers receive the
    `MutableStateFlow<UiState>` and update it. No second state holder.
*   **Fakes stay valid:** `MainViewModelTest` builds the ViewModel with fakes;
    the controllers only use constructor dependencies the ViewModel already
    receives, so no test changes are needed.
*   **Process memory stays put:** `rememberDecoyOpened` /
    `decoyOpenedInThisProcess` remain in `MainViewModel` (they are process
    state, not appearance state).

## Clusters

| Cluster | Functions (approx.) | Notes |
| --- | --- | --- |
| Appearance & cache | ~9 | theme, lite mode, editor-on-apply, reset, cache size/clear, onboarding — first slice |
| Wallpaper actions | ~15 | download, share, apply (system/lock), set color |
| Collections | ~15 | local collections CRUD, collection detail |
| Favorites | 2 | toggle and remove favorites |
| Feed | ~15 | refresh, pagination, filters, search, daily |
| Studio / admin | ~30 | sign-in, upload, categories CRUD, wallpaper edit, bulk tags |

## Slices

1.  **Appearance** → `AppearanceController` (merged).
2.  **Favorites** → `FavoritesController` (merged): `toggleFavorite` and
    `removeFavorites`. `loadMissingFavorites` stays in the ViewModel because
    it also touches the network and the feed cache.
3.  **Wallpaper actions** → `WallpaperActionsController` (merged): download,
    share, apply, live wallpaper and cancellation, with the action token.
    The error-message map and the by-id lookup stay in the ViewModel and are
    passed in as lambdas.
4.  **Collections** → `CollectionsController` (merged): detail loading and
    CRUD mutations, with the detail-state `UiState` extensions. Shared
    helpers (feed cache writes, local save, quiet reload, error mapping)
    stay in the ViewModel and are passed as lambdas.
5.  **Feed** → `FeedController` (merged): first page, pagination, filters,
    search, color classification, daily wallpaper and the feed cache. Shared
    helpers (local-collections merge and prune, the reload metadata loaders,
    the tag-catalogue store and error mapping) stay in the ViewModel and are
    passed as lambdas; wallpaper detail and related wallpapers also stay.
6.  Studio → `StudioController` (largest cluster).

Each slice lands as its own PR with CI green before the next starts.

## Outcome so far

*   `AppearanceController` extracted (~90 lines): appearance store, editor
    on apply, reset, cache size/clear and onboarding completion. MainViewModel
    delegates to it with the same method signatures.
*   `FavoritesController` extracted: toggle and bulk remove, keeping the
    `favoriteExtras` cleanup and the single removal message in the controller.
*   `WallpaperActionsController` extracted (~290 lines): download/share/apply
    flows with their progress state and cancellation token.
*   `CollectionsController` extracted (~590 lines): collection detail
    resolution (memory → cache → network) and all mutations, local and
    remote.
*   `FeedController` extracted (~640 lines): cache hydration, first-page
    loads with their metadata, pagination, search/category/tag/color
    filters, lazy color classification and the daily wallpaper, with their
    jobs and the in-memory color cache.

## When to stop

Once every cluster is extracted, `MainViewModel` should be a thin shell of
delegates plus the state definition. If the remaining shell is small enough,
the delegates may move to the screens later — but that is optional and out of
scope for this plan.
