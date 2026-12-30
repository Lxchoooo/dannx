# Changelog

What changed in DannX, newest first. An entry is added when a block of work is
closed and when a version is published. Maintainers keep the technical detail in
the repository history.

## Unreleased

### Changes

- Removed the legacy admin session and remote collection editing: editable collections now live only on the device, and server collections are read-only.

### Fixes

- Collections, offline feed and wallpaper colours stay consistent after edits, imports and cache clears.
- Update reminders, wallpaper rotation and widget collections handle empty or offline results better.
- The editor keeps its image when a preview fails and validates local copies before applying.

## v2.0.1

### Detail and similar wallpapers

- The related row now leads with wallpapers that look alike, found by
  perceptual hash on the server and labelled "Similar"; when there are
  fewer than usual it tops up with the current tags or category.
- Related cards load over their dominant colour, and an edited bitmap
  keeps its colours when it is applied.

### Widget

- Expressive silhouettes and a redesigned placement screen with a real
  wallpaper preview; the source still defaults to your widget settings.
- The widget can be reconfigured from the launcher without removing it,
  and its rendered image stays under the size budget the home screen
  accepts, so it no longer comes up blank.

### Updates

- A published release is announced on launch on every screen.
- A background check every 12 hours posts a notification when a new
  version is out (only with notification permission), with a postpone
  action.

### Theme and editor

- Applying a wallpaper to the home screen from DannX feeds the theme
  colour immediately; applying to the lock screen does not move the
  active theme.
- The editor's progressive blur runs on a native Rust core, with the
  Kotlin path kept as a fallback.

### Motion

- The shared photo flight to the detail uses the same spatial spring as
  navigation, remeasured each frame so the picture never stretches
  between aspect ratios.
- Tab switches now spring with a subtle scale, cards shrink their corner
  radius when pressed or selected, and haptics are semantic (tick,
  confirm and reject instead of one buzz for everything).
- Swipe sideways on the detail photo to move to the previous or next
  wallpaper, with resistance while dragging and a spring back.

### First run and branding

- The welcome is now five literary pages drawn at random from a pool of
  twenty public-domain quotes per language; long-press a quote to reveal
  its author in a sliding banner.
- A sixth setup page asks for the notification permission inside the
  welcome, so the system dialog no longer interrupts Home.
- Home greeting: the line under the title rotates quotes by time of day
  (tap it for the next one; always on, no toggle in Settings), Morphe-style.
- New DX monogram logo across launcher (adaptive, legacy and monochrome
  themed), splash, and About: the original monogram in black on a white
  tile, with no texture or gradients.

### Fixes

- The daily wallpaper card reloads when the local date changes, and
  detail lookups fetch ids in chunks instead of truncating at 100.
- The colour pill under the search bar scales with its label, the fake
  home dots are gone, and the category picker is virtualised so long
  lists stay smooth.
- Pull-to-refresh on a remote collection now reloads it from the server,
  updates the cached copy and the open list when a wallpaper is added.
- Changing filters while offline re-filters the cached feed instead of
  keeping the previous subset; the colour filter classifies wallpapers
  added while a batch was still running.
- The shared-image editor keeps its temporary image across rotation; the
  backup export/import includes the theme-sync option and refreshes
  recent searches and app settings in memory after import.
- Pending spinners on Home, Collections and the share screen now use the
  expressive loading indicator.

### Privacy and internal work

- Session values stored by older builds are migrated to encrypted
  storage on read, storage upload paths are validated, and backup
  imports are capped in size.
- Dead actions and resources from the home/navigation cleanup were
  removed, the baseline profile was regenerated, instrumented tests
  also run nightly, and CodeQL analyses with a supported Kotlin in its
  own runner while the app keeps building with the catalog version.

## v1.9.7

### Search and colours

- The colour filter under the search bar is now an expressive tray: the
  selected swatch grows into a pill with its name and a check, the row fades
  at the edges, and the chosen colour scrolls into view.
- The category row on Home shares that edge fade, and the detail screen shows
  the wallpaper's dominant colour as a pill that filters Home when tapped.

### Features

- Automatic rotation: period, source (feed, favorites or a collection),
  Wi-Fi-only and target screen, applied by a periodic worker.
- Portable JSON backup: export and import favorites, local collections,
  appearance, rotation and widget settings. Session tokens are excluded.
- Widget source (daily, random or collection) chosen per widget instance
  at placement time.
- Theme follows external wallpaper changes live when sync is on
  (default), via an `OnColorsChangedListener`.

## v1.9.6

### Features

- Home now has a Downloaded row with the wallpapers saved to the gallery,
most recent first, so a download stays within reach even after it leaves
the feed.
- Tapping the daily wallpaper widget now opens that wallpaper instead of
the home feed.
- The welcome screens now explain what DannX is and how to find and apply
a wallpaper, instead of only introducing the look.

### Updates

- The in-app updater now compares the version code as well as the version name,
so a build from `main` notices the published release of that same version.
- Image loading moved to Coil 3, and the startup baseline profile was
regenerated against the current code. Dependencies updated across the
board (Kotlin 2.5.0, Gradle 9.9.4, Compose BOM 2026.12.00).

## v1.9.5

### Privacy

- Session tokens, email and user id are now encrypted on the device before
being stored. If the stored values can no longer be decrypted, the session
reads as signed out and the user signs in again.
- If the app closes unexpectedly, only the most recent crash report is kept,
on the device. It can be viewed and shared by hand from Settings and is
never sent automatically.

### Sharing

- Sharing a batch of images from another app now processes at most ten
images, so a large selection cannot stall the preview or the apply flow.

### Tests

- Instrumented tests now cover downloading an image to disk, saving it to
the system gallery including rejecting a response that is not an image, and
opening the image editor and applying a wallpaper from it on an emulator.

## v1.9.4

### Home screen

- Fixed the daily wallpaper widget showing only its dark background: the
  image is now sized down before it reaches the home screen.

## v1.9.3

### Home screen

- Daily wallpaper widget: long-press the home screen, pick DannX, and the
  wallpaper chosen for today sits right there. Tap it to open the app. It
  refreshes once a day and always matches the in-app daily card.

### Screens

- Empty and error states speak in a warmer voice in all four languages
  ("The wall is still bare", "Nothing matches — yet", "The signal faded").
- Messages (snackbar) use the app's large rounded shape, empty-state badges
  breathe gently (Lite mode and reduced motion keep them still), and the
  onboarding pager dots can now be tapped to jump between pages while the
  main button presses with a spring.

## v1.9.2

### Performance

- The detail screen observes only the active action at the top level and reads
  download progress inside an isolated block, so each percentage no longer
  recomposes the whole wallpaper detail with its photo, tags and related cards.

## v1.9.1

### Tablets

- Collections uses two panes on medium and expanded widths (tablets in portrait
  and landscape): the list stays on the left at a phone-like width and the
  selected collection opens on the right, with the floating dock still available
  and the system back gesture closing the pane before leaving the tab. Phones
  keep the existing full-screen detail route.
- The list always uses one column and the detail picks 2, 3 or 4 columns from the
  pane width instead of the window width, so cards keep their phone-like
  proportions instead of growing huge.

### Performance

- The featured carousel card folds its press scale, clipping and static border
  into one cached-outline draw pass instead of three modifier nodes, so pressing
  a page no longer rebuilds the chain and the hero keeps a single draw layer.
- The studio wallpaper row memoises the joined tag label, so selecting rows or
  refreshing the studio no longer allocates a new string per visible row.
- Settings, collections, the studio cards, the apply sheet, the update banner and
  both card variants share one remembered subtle border stroke and outline
  colour, so scrolling, theme changes and the card selection animation no longer
  allocate a `BorderStroke` or copy the outline colour per recomposition.
- The studio tag catalogue is built already sorted by its normalised key, so the
  tag panel no longer re-sorts the whole list or lowercases every tag per
  comparison; each search still only filters the sorted catalogue.
- The wallpaper card folds pressure, clipping and the animated selection border
  into one cached-outline draw pass, reading both progress states in the draw
  phase, so pressing the card or entering multi-select no longer recomposes it
  and its children on every animation frame or leaves two draw nodes per card.
- The tag rename dialog indexes every studio tag label once when it opens, so
  typing a new name looks the merge candidate up in a map instead of walking
  all wallpapers and their tags on every keystroke.
- Onboarding's animated backdrop and finish stage read the shared accent state
  themselves, so a page change only recomposes the backdrop instead of the whole
  welcome screen with its pager and page contents.
- The feed skeleton reuses one rounded shape for every placeholder block instead
  of allocating it per block.
- Expressive filter chips rebuild their morphing shape only when the rounded
  corner percentage changes, not on every animation frame.
- Onboarding reuses its backdrop blob shape across frames instead of recreating
  it while the accent animates.
- The detail screen trims its tag chips and builds its clock formatters once, so
  download progress and the minute tick no longer re-slice the tag list or
  allocate a new formatter for the lock-screen preview.
- Onboarding resolves its page accents and logo palette once per theme instead
  of rebuilding both lists on each recomposition, shares the specs of its
  page-driven colour and content fades, and the logo card reuses a single
  rounded shape for its shadow, clip and border.
- Download and apply progress is collected inside the detail destination, so a
  changing percentage no longer recomposes the whole navigation host.
- The detail screen's lock-screen preview reuses its clock and date text styles
  instead of rebuilding them on every minute tick.
- The theme keeps one standard and one expressive motion scheme instead of
  creating them on every recomposition, which matters while the palette
  animates and the theme recomposes each frame.
- The lock-screen preview overlay memorises its clock and date text styles and
  shares their shadows, so adjusting the editor no longer allocates a style copy
  and a shadow on each recomposition.
- The favourite heart shares its snap, pop and settle springs across cards
  instead of allocating them on each recomposition of the feed.
- Wallpaper cards keep their click modifier between recompositions and read the
  latest callbacks from state, so a favourite toggle no longer rebuilds the
  clickable chain of every visible card.
- The feed skeleton builds its shimmer gradient once per block size and only
  translates the drawing each frame, instead of allocating a brush and shader
  per block per frame while loading.
- Motion's spring and fade specs are created once and shared, so recomposing a
  card no longer allocates a new spec for each animation it starts.
- The shared image transition between card and detail reuses one bounds tween
  and builds each wallpaper key once, so card recompositions no longer allocate
  them again.
- Staggered cards share their fade and slide enter transitions instead of
  rebuilding the animation specs for every item and recomposition.
- The editor preview reuses its paint, colour filter, blur mix and
  vignette/grain shaders across frames, so dragging the crop or zoom no longer
  rebuilds them for every frame.
- Studio's recent order resolves each wallpaper's sort key once instead of on
  every comparison, matching the title and category orders.
- The wallpaper editor keeps its top scrim gradient between recompositions, so
  dragging crop and adjustment sliders no longer rebuilds it on every frame.
- Startup no longer waits for the offline cache to finish decoding before
  requesting the first page: both run at once and whichever paints first wins,
  so a cold start shows content sooner.
- Onboarding badges, logo cards, halos and the palette swatch now keep their
  gradient brushes across recompositions instead of rebuilding them on every
  pass.
- The feed skeleton reuses its shimmer palette and block heights instead of
  allocating a new colour list for every block on every animation frame.
- The wallpaper detail caches its accent halo and lock-screen scrim gradients,
  so recompositions from zoom, action progress and the clock no longer allocate
  a new brush each time.
- The offline cache hydrates its wallpaper and collection files in parallel,
  including the failure fallback, so startup no longer waits for two disk reads
  and JSON parses one after the other.
- Derived lists in the UI state (filtered feed, featured, favourites, tags,
  suggestions, collections and category options) are computed once per state and
  only when a screen actually reads them. Before, several getters re-filtered and
  re-sorted the feed on every read, and the studio list was rebuilt on every
  state copy.
- Selection sets and selected items in Favourites and collection detail are
  remembered per selection change, so scrolling and animations no longer rebuild
  them on every recomposition.
- The studio tag panel sorts the catalogue once per studio list, and each search
  only filters that already sorted list instead of decorating, lowercasing and
  re-sorting every tag on each keystroke.
- The bulk tag editor indexes the selected ids once and counts affected
  wallpapers in a single pass, instead of scanning the selection per wallpaper
  and building an intermediate list just to count it.
- Locale-aware sorting uses `Locale.ROOT` consistently, and uppercase labels and
  category names in cards are cached per wallpaper instead of recomputed when a
  card recomposes.
- Search precomputes and caches the normalised text (title, category, author and
  tags) and the lowercased tags per wallpaper, so each keystroke only compares
  strings instead of running accent stripping and regex splitting again. This
  also covers tag filtering, which now compares pre-lowercased values.
- Coil keeps an explicit memory cache capped at 20% of the app heap and a disk
  cache capped at 256 MB in the existing `image_cache` folder, so storage use no
  longer grows without bound on devices with lots of free space. Image requests
  reuse the API connection pool with their own dispatcher, avoiding TLS
  handshakes without competing with data calls.
- The root no longer collects the UI state twice: `MainActivity` passes the
  already collected state down to the tree.
- Tag chips, tag rules and search suggestions reuse indexes built once per
  state, so a recomposition or a typed letter no longer re-normalises the whole
  tag catalogue and author list. Category lookups use the same indexed path.
- The home feed no longer invalidates its filtered list when colour
  classification finishes in the background unless a colour filter is active.
- Collections builds one wallpaper index per feed snapshot instead of scanning
  the feed for every card, and the cover reuses the feed thumbnail cache. The
  featured hero requests the pixels of its actual carousel page, not the whole
  window.
- The studio collection order dialog indexes wallpapers once, and the tag panel
  checks orphan rules against a prepared set instead of comparing every rule
  with every tag.
- Search normalisation takes a fast path for plain ASCII text, and tag splitting
  and the primary tag skip their regex when there is nothing to cut, so building
  the caches no longer pays for accent stripping on every title or hashtag.
- Home remembers the normalised tag and author groups while the catalogue and
  feed are unchanged: typing only compares ready strings instead of re-running
  Unicode normalisation and deduplication on each keystroke.
- Sorting by title, category or tag name precomputes each lowercase key once
  instead of rebuilding it inside every comparator call, and tag filters use a
  set for the selected values instead of scanning the list per wallpaper.
- The detail screen remembers the previous and next wallpaper per feed snapshot,
  the collection cover counts visible wallpapers in one pass, and the card click
  and shared-image modifier chains are reused across recompositions.
- Resolved wallpaper accents are cached per URL, so returning to a wallpaper
  reuses the colour without decoding its thumbnail again and without flashing
  the previous screen's accent.
- The offline feed cache keeps its last decoded result in memory, so merging a
  page, opening details, loading related wallpapers or restoring a collection no
  longer re-reads and re-parses the same JSON file each time. Writes and the
  cache clear keep that snapshot in sync.
- Tag chips reuse a normalised key per visible label, so a recomposition no
  longer re-splits and lowercases every chip, and related wallpapers precompute
  their title keys before sorting.
- Local collections and downloaded paths keep a decoded copy in `Prefs`, so the
  feed merge and startup no longer re-parse the same JSON on every read; saving
  keeps that snapshot up to date.
- Recent searches and the wallpaper of the day use the same in-memory snapshot:
  the daily copy is tied to its date, so a new day re-reads instead of reusing
  yesterday's pick, and clearing the history drops the cached list too.
- Feed and detail-page responses discard archived, deleted and path-less rows at
  the DTO before building `Wallpaper` objects, so rows that would be filtered
  out no longer pay mapping and tag cleanup.
- Bulk tag edits index the studio list by id once, and toggling a tag normalises
  each current label once instead of twice.
- Opening a collection requests its row and its items in parallel instead of
  waiting for two round trips in series.
- The studio wall filter applies archived, category, featured and text checks in
  a single pass, and each card builds its test tag once instead of on every
  recomposition.
- The home filter merges the deleted-row check and the optional colour filter
  into one pass, so selecting a colour no longer builds two intermediate lists
  and clearing it no longer copies the whole result just to keep it unchanged.
- Random home order computes each wallpaper's shuffle key once and sorts the
  decorated pairs, instead of rehashing the id inside every comparison.
- Card and featured-card accessibility descriptions are formatted once per
  wallpaper, so favouriting or pressing a card no longer re-resolves and
  re-formats the same string on every recomposition.
- Merging the tag catalog walks the feed once and appends the first value of
  each unseen label, instead of building and sorting a usage-count map just to
  discard its order.
- Favourites combine the feed and the extra list in one pass with a seen-id set,
  keeping the first object per id as before while filtering non-favourites and
  deleted rows during the same walk, instead of concatenating and materialising
  two intermediate lists.
- Feed pagination, collection merging, the offline cache and the demo studio
  list share one `mergeDistinctBy` helper that keeps the first object per id
  without building the concatenated list first.
- Ranking related wallpapers skips candidates with no shared tag or category
  before allocating their sort triple, instead of building and then discarding
  every zero-score entry.
- The unfiltered feed is returned as-is instead of copied: `filterWallpapers`
  short-circuits when there is no query, category or tag, and the home filter
  reuses that list when nothing is deleted, so loading and clearing the search
  no longer walk and allocate the whole feed twice.
- The home tag row keeps its selection and filter callbacks stable per catalog,
  feed and tag set, so typing in the search box no longer re-arms every visible
  chip when the tags themselves did not change.
- The root groups every ViewModel callback in a single immutable holder
  remembered per ViewModel, so each state emission no longer allocates new
  method references or re-arms screens whose visible data did not change.
- Dock labels resolve once per configuration and the home clear-filters action
  is remembered at the root, instead of re-reading strings and rebuilding the
  lambda on every root recomposition.
- Category names and the fallback category options build in a single pass with
  a normalised map that keeps the first display value, instead of chaining map,
  filter, `distinctBy` and sort over several intermediate lists.
- The studio wall filter resolves whether the query is blank once per call
  instead of once per wallpaper.
- Home builds the category row and the new-wallpaper row with direct loops:
  blank removal, deduplication and the prefix happen in one pass with a
  pre-sized result, and the new row stops at its limit instead of wrapping the
  feed in a sequence of filters and taking a slice.
- Favourites skip the selection set and the selected-item filter while nothing
  is selected, answer "all selected" from the already filtered items instead of
  scanning the grid again, and reuse that remembered set when removing.
- Collections indexes the feed in a pre-sized `HashMap` for id lookups, since
  no caller iterates the index, instead of paying for the ordered map that
  `associateBy` builds.
- Collection detail mirrors the favourites selection path: no set or selected
  item scan while idle, all-selected derived from the already filtered list,
  and bulk removal reuses the remembered set.
- The studio overview counts archived and featured wallpapers in one walk,
  remembers the derived studio list by its source lists so unrelated state
  copies no longer rebuild the demo merge, and reads the trash count once.
- The whole studio (walls panel, featured order, category and tag panels,
  dialogs and bulk tag editor) shares one `rememberStudioWallpapers` helper
  keyed by the demo flag, the feed and the admin list, so the demo merge is
  reused across state copies and the published count no longer resolves the
  lazy list inside the lazy row.
- The wallpaper editor checks for unsaved changes with direct field
  comparisons instead of building and comparing two six-string lists on every
  keystroke, and its tag draft is parsed once per text instead of on every
  recomposition of the sheet.
- The publish panel parses its tag text once and reuses the result for the
  category rule and the preview, so typing the title no longer re-runs the tag
  splitter; the tag editor derives the shared category in one early-exiting
  pass, and the collection order dialog indexes its wallpapers in a pre-sized
  `HashMap` since it only looks ids up.
- The editor chrome reuses top-level shapes and borders for its pills, toolbar,
  tool buttons, panel and filter thumbs, and the skeleton loader shares one
  rounded shape across blocks, so recompositions no longer allocate style
  objects.
- The expressive chip caches the 19 integer shapes of its corner morph, so the
  selection animation stops creating a shape per frame.
- The onboarding backdrop hands the animated accent down as a `State` and reads
  it only inside the background and finish stages, so a page change no longer
  recomposes the whole welcome screen with its pager and lists.
- Wallpaper and featured cards share their bottom scrim gradients instead of
  allocating one brush per visible card.

### Feed

- The featured carousel moves the photo with a soft parallax again and cards
  respond when pressed. Both effects are drawn in the same pass, so idle cards
  no longer keep a graphics layer and scrolling does not recompose them.
- The rounded card clip is cached per size instead of rebuilding its path on
  every frame.
- The featured carousel now shows an animated page indicator; tapping a dot
  jumps to that page, and with many featured wallpapers it switches to a compact
  counter.
- A “New” row above the grid previews the latest wallpapers with the thumbnails
  that are already precached, skipping the ones shown in the hero and the
  wallpaper of the day.
- The explore grid can be ordered by newest, name or shuffled from a menu in the
  section header. The shuffle is stable, so loading another page does not
  rearrange what is already on screen. “Featured” stays as the category chip it
  already was, so the same word no longer appears twice.
- Section titles, counts and the wallpaper-of-the-day badge use the emphasized
  type scale and expressive pills.
- Settings icons, the empty/error states and the onboarding page badge now sit
  inside Material 3 Expressive scalloped badges instead of flat rounded boxes.
- The floating dock casts a soft shadow tinted with the primary colour instead of
  a neutral grey one, so it follows dynamic colour and reads as a floating
  surface rather than a hard edge.
- The dock also has a subtle vertical glass gradient and a brighter top edge, so
  it looks lit instead of flat while keeping its opaque, readable fill.
- “Surprise me” is a tonal pill, visually separate from the category filters it
  shares a row with.

### Detail

- The apply button grows and shrinks with its label as it moves between Apply,
  Applying and Applied, instead of sitting at a fixed half-row width.

### Sheets

- The apply, colour and editor sheets use a compact 32 dp drag handle. Material
  keeps the full-width touch target, the tooltip and the expand, collapse and
  close actions.

### Fixes

- Offline cache no longer keeps archived or deleted wallpapers, and archiving
  removes the wallpaper from the cache.
- “Load more” stays available after the app starts with cached content.
- HEIC/HEIF uploads read their real size before scaling.
- The update banner’s “Later” postpones the reminder for three days instead of
  discarding the version forever.
- Release builds fail when `VERSION_CODE` is missing instead of falling back to
  a fixed value.

### Scripts

- `release_notes.py` also understands `## Unreleased` in the changelog.

## v1.9.0

### Updates

- A banner on the home screen announces a new version when the app starts, with
  Download, Later and a shortcut to Settings. Downloading from it uses the same
  verified APK download and progress as the updater in Settings.
- New "Show update banner at launch" setting, on by default. Turning it off
  keeps the passive update badge in Settings but stops the banner.

### Favorites

- The Favorites tab now loads saved wallpapers by id when they are not in
  the current feed, so a favorite saved from a search or from an older page no
  longer disappears after restarting the app. The saved counter matches the
  list.

### Settings

- The cache size shown in Settings now includes the editor's downloaded
  originals, the temporary copies made for sharing, the uploads being
  prepared and the image applied to the wallpaper, and clearing the cache
  removes those folders as well.
- File sizes round before choosing the unit, so a value just under a megabyte
  reads "1 MB" instead of "1024 KB".

### Sharing

- Sharing a selection no longer deletes the first images of the batch when it
  has more than eight wallpapers: the cache is pruned once before preparing
  the files instead of after every one.

### Privacy

- The upgrade migration that moves the session out of the backed-up
  preferences file now also removes the old admin email and user id when no
  tokens are present, instead of leaving them in the backup.

### Colors

- The color filter now also reads color tags inside composite values such as
  `#rojo #noche`, the same way the rest of the app splits tags.

## v1.8.0

### Languages

- Full interface translations for Portuguese (Brazil) and French, in addition
  to English and Spanish. The app follows the system language.
- On Android 13 or later, the per-app language picker offers all four
  languages.

### Detail screen

- A preview button shows the wallpaper behind a simulated lock screen with the
  current time, today's date and a few generic shortcuts. It closes by tapping
  anywhere, with the close button or with Back, and respects Lite mode.
- A “You may also like” row lists up to five wallpapers that share tags or a
  category, never the current one, and is hidden when there is nothing to show.
- Opening a related wallpaper replaces the current detail entry in the back
  stack. The row uses cached wallpapers first and asks the server only when it
  needs more.

### Performance

- Baseline profile generated by measuring the app on an emulator, replacing the
  handwritten one: cold start improved from 973 ms to 729 ms (−25%) and warm
  start from 75 ms to 57 ms (−24%).
- New Macrobenchmark module with cold-start and feed-scroll measurements, plus a
  manual CI job that runs them on an emulator.
- First reference measurement for cold start on the API 34 emulator.

### Stability

- Maintenance and stability improvements.
- CI builds and publishes only the signed release APK, so every download
  installs over the app already on the phone.
- Backend query guards: statement timeouts for anonymous and authenticated
  roles, plus `pg_stat_statements` measurement of the real catalogue queries.
- Screenshot tests cover the key screens in the four languages and both
  themes, so a layout break or a translation overflow fails the build.
- Repository checks now cover the workflows and the scripts.
- The feed no longer skips wallpapers while loading more pages, and changing the
  tag selection always starts from the first page.
- Download requests send the real app version.
- Dependencies updated, including Android Gradle Plugin 9.5.1.

### Documentation

- The roadmap, the security notes and the screenshots guide describe the current
  state of the repository again.
- Pull requests that only touch documentation no longer get stuck waiting for
  the required checks.

## v1.7.0

### Tags

- A tag written in capitals or lowercase now counts as the same tag: it is shown
  with a single spelling and the Home filters find it either way.
- Home lets you pick one or several tags, and the selection is kept when you
  move between screens.
- Tags with spaces, commas or symbols work like any other tag.

### Stability

- Stability and maintenance improvements.

## v1.6.0

### Updater and feed

- Settings now checks the latest GitHub release, downloads the APK into the
  internal cache and opens the system installer. If unknown apps are not
  allowed, the matching setting is opened.
- The feed asks for 30 wallpapers per page and loads the next one at the end,
  without duplicates.
- Search, category and tag are resolved on the server. Search covers title,
  category and author; tags match exactly.
- The cache is still capped at 400 wallpapers and now merges after each page. It
  is only written when no filters are active.
- A “Surprise me” chip opens a random wallpaper from the current result and
  avoids repeating the last one.
- Accessibility pass: roles and states on cards, favourite descriptions, touch
  targets and large-text scaling.
- Release notes are read from an English file per version.
- New tests for version comparison, updater, pagination, filters and cache.

## v1.5.0

### Studio: trash and bulk actions

- Bulk actions in the Studio are applied as a single operation: feature,
  archive, move to a category, delete and restore. If one fails, no half-done
  batch is left behind.
- New trash: deleting a wallpaper no longer removes the image. It can be
  restored, deleted permanently or emptied from the Studio.
- Deleted wallpapers are purged automatically after 30 days, and the scheduled
  cleanup removes the leftover files.
- Bulk actions fall back to sequential calls when the server has not been
  updated yet. The trash does require the new version.
- Content adds a preview of the cover with the current sentence, notice and
  featured wallpapers.
- New tests for moving to the trash, restoring, emptying and keeping the local
  state after archiving or moving in bulk.

### Translation and editor

- The whole interface moves to string resources and is translated to English; no
  hardcoded text is left on the screens.
- Strings can be resolved from the ViewModels and from non-Compose layers.
- The editor adds real progressive blur: three preset levels, blending between
  adjacent levels and a final render on a reduced copy.
- The blur is computed once per level; moving the control does not blur the
  image again.
- New tests for the blur: uniformity, variance, alpha and blending.

### Documentation and community

- Contributing guide with setup, style, tests and a pull request checklist.
- Code of conduct based on Contributor Covenant 2.1.
- Security policy with the private channel and the project practices.
- Roadmap with priorities, status and things that will not be done.
- Privacy policy, linked from the README and from Settings.
- The README stops showing screenshots that did not exist; they were updated
  with the 1.5.0 build.
- Issue templates updated: 1.5.0, Editor and Privacy sections, and a fixed
  contributing link.

### Stability and internal maintenance

- Hardened the backend, the signing and the distribution of the app.
- Release builds are signed with a key kept outside the repository, and tags
  publish that APK instead of a debug build.
- Version numbers come from Gradle properties; CI uses the run number and the
  tag.
- The pipeline is split into verification (lint and tests on every pull request)
  and packaging (signed APKs on `main` and tags).
- Collections are private by default, on the server and in the app when the
  field is missing.
- Release APKs no longer include debug logs.

### Improvements

- Settings adds About (version, links and third-party licences) and a direct
  link to the privacy policy.
- On Android 13 or later, Settings includes Language and opens the per-app
  language picker, so the language can change without touching the phone.
- About adds “Share DannX” with the repository link.
- The feed search shows a button to clear the text when there is an active
  query.
- Search keeps the last 8 queries and offers them as chips when the field is
  empty, with an action to clear them.
- The Studio adds a summary with counters and shortcuts to published, archived
  and featured wallpapers.
- My wallpapers lets you search, filter by category or featured and sort by
  date, title or category.
- Each wallpaper can be featured or unfeatured without opening the editor, and
  the Studio can be refreshed from the header.
- Categories can be reordered with arrows and the new order is saved.
- The Studio adds Content to edit the cover sentence and the global notice. The
  texts are saved on the server and read without a session.
- My wallpapers lets you select several wallpapers and feature, unfeature,
  archive, restore, move or delete them in bulk.
- Editing a wallpaper allows changing the author as well as the title, category,
  tags and featured state.
- The Studio adds Featured to reorder the carousel with arrows; the order is
  saved and respected by Home.
- The wallpaper screen adds side buttons to move to the previous or next one
  without going back to the feed.
- The feed cache is capped at 400 wallpapers and 100 collections so it cannot
  grow forever.
- CI publishes the R8 mapping for 30 days so obfuscated crashes can be read.
- Release notes are generated from the published version section, with a
  fallback text when it is empty.
- New cache tests (cap and corrupt file) and string resolver tests.
- Gradle updated to 9.9.0; the outdated version warning in CI is gone.
- The debug job runs only on pull requests: on `main` the rolling build is
  enough, so one runner per push is saved.
- Settings includes “Check for updates”, which opens the latest release.
- Dependabot groups minor updates for AndroidX, Kotlin and the build tools.
- The editor marks its state and filters as immutable to reduce recompositions.
- Local builds move to version 1.5.0.
- Updated `core-splashscreen` 1.2.0, `kotlinx-coroutines-test` 1.11.0 and the
  `setup-java` 6.2.0 and `download-artifact` 8.0.2 actions.
- Lint warnings cleaned up: KTX extensions in preferences, URIs and bitmaps,
  window sizes in Compose and an unnecessary `super` call.
- The detail screen shows a “this can take a moment” hint while applying a
  wallpaper.

## v1.3.0

### Experience

- Updated libraries: Compose BOM 2026.09.00 (Compose 1.11), Material 3
  1.5.0-rc01 for the official Expressive kit, core 1.19.1, activity 1.13.0,
  lifecycle 2.11.0, navigation 2.10.2 and graphics-shapes 1.1.0.
- The whole theme uses expressive motion, and the onboarding shows brand shapes
  as a decorative background.
- The welcome onboarding gets its first pass: three full-screen pages with a
  horizontal pager, display typography and accent shapes, in the Material 3
  Expressive style. It is shown once and can be skipped.
- The Studio tab no longer sits in the bottom bar; it opens as a standalone
  screen.
- The feed adapts to the screen size: 2 columns on phones, 3 on small tablets
  and 4 on large tablets or split screen; the hero is limited so it does not
  cover the rest.
- Accessibility: favourite and remove buttons are at least 48 dp, TalkBack reads
  each card as one sentence, back arrows are mirrored in right-to-left
  languages, and images show a loading indicator and a notice when they fail.
- Removed unused code.

### Fixes

- Tag operations, category renaming, deleting with reassignment and reordering
  collections use a single operation on the server when it is available, and
  keep the previous path otherwise so compatibility is not broken.
- Debug APKs from CI are signed with the same key as release when the secret is
  available, and use the run's version number so they install on top without
  uninstalling.

### Stability

- When the app comes back or refresh is tapped, the previous feed stays visible:
  it is no longer replaced by the loading skeleton. Only a thin progress bar
  appears while it refreshes in the background.
- If collections fail but the feed responds, a small notice is shown without
  hiding the content.
- A 403 has its own message instead of being confused with an expired session.
  The server error message no longer mixes English and Spanish.
- Parsing errors are no longer retried: they are deterministic and retrying only
  delayed the notice.
- The feed cache is written atomically (temporary file and replacement), so a
  close in the middle of a write does not corrupt it.
- The detail image is requested at screen size instead of full resolution, to
  use less memory and avoid out-of-memory closes.

### Robustness

**Errors and network**

- Typed network errors: no connection, server down, expired session or
  unexpected failure, each with its own message.
- Retries with exponential backoff only on transient failures; never on 4xx
  errors or an expired session.
- Timeouts set to 15 s for connection, 45 s for reading and 120 s for writing.
- On a 401 the token is renewed once and the request is retried; if it fails
  again, the session closes cleanly with a notice.
- Image uploads stream from the URI in blocks instead of loading the whole file
  into memory.

**Screen states**

- A sealed loading state (loading, content, empty, error) replaces loose
  booleans.
- Every screen shows the four states: a light skeleton, content, an empty state
  with useful text and an error with a Retry button.
- New strings for those states.

**Offline and cache**

- The last feed and collections are stored on disk.
- Without a network the saved content is shown with a discreet “Offline”
  notice.
- Download, apply and share are disabled offline; favourites and local
  collections keep working.
- Coming back to the app refreshes once and only when there is a network.

**Navigation and state**

- Single-top navigation on the detail and collection screens: double taps no
  longer stack screens.
- Filters, search and the selected image survive rotation and the system killing
  the app.
- Concurrent refreshes are cancelled: requests and states do not stack.

**Tests**

- The ViewModel no longer depends on Android and is tested on the JVM with
  fakes.
- New tests: cancelled refresh, transient error with retry, 401 with refresh,
  offline cache, download and duplicates, and the retry policy.

### Performance

- Action state (download, apply, share) lives in its own flow: progress no
  longer recomposes the whole app.
- Models and UI state are marked immutable.
- The hero carousel reads its state only in the draw phase.
- Image requests are remembered; hero and covers use explicit sizes.
- Gradients are remembered, redundant clipping removed and the bottom bar no
  longer animates on tab changes.
- Base profile with the profile installer and manual rules.
- FPS overlay: one update per second.
- Compose compiler reports are published on every CI run; they showed that the
  main ViewModel was unstable and invalidated the whole app.
- The main ViewModel is marked stable and thumbnails are prefetched once per
  feed load.
- RGB_565 for thumbnails stays as a documented option, off by default: it saves
  memory and decoding but adds banding to gradients.

### Core features

**Apply wallpaper**

- Bottom sheet with Home screen, Lock screen and Both.
- Fixed the out-of-memory crash: the bitmap is measured, a sample size is
  calculated and only the needed region is decoded.
- Center crop to the screen ratio: the image is scaled to the exact size,
  without stretching or bands.
- Everything on a background thread, with progress, a cancel button and clear
  messages.

**Download**

- Streamed straight into the gallery: the image is never fully loaded into
  memory.
- Visible progress with a percentage and a cancel action that removes the
  pending row.
- Unique name and real extension detected from the file signature, not only from
  the content type.
- Duplicate detection: if the file is still on the phone, the existing copy can
  be opened or downloaded again.
- Final snackbar with an Open action.

**Zoom**

- Pinch, drag and double tap (1x ↔ 2.5x) with animation.
- Scale between 1x and 5x, with drag limits based on the scaled size.
- Zoom and pan survive rotation.

**Share**

- The image is shared from the cache with a temporary read permission.
- Sharing no longer leaves a copy in the gallery.
- Old shared files are cleaned up.

### Audit

- Full review of the project: code, resources, build, CI and the server setup.
- Prioritised risk report (critical, important, minor) with the open points at
  the time.

### Earlier performance work

- Uniform 2-column 9:16 grids (instead of a staggered grid) in Explore,
  Favourites and collection detail.
- Deterministic thumbnail pipeline: fixed size in cards and prefetch, prefetch
  limited to 12 with low priority and a short delayed start.
- Limited decoding parallelism and a short crossfade only on the hero.
- New adaptive icon with a monochrome layer, splash screen and shortcuts.
- Stable debug signing so updates install on top without uninstalling.
- Professional README and development texts moved out of the app.

### Verification

- CI builds debug and release (R8 with minify and resource shrinking) and runs
  unit tests on every push to `main`.
- New tests for crop geometry and sampling, and for zoom limits.
