# Motion (v1.1)
- First frame: `ConversationRepository.known(threadId)` seeds the ViewModels' initial state; `Avatar` keeps a byte-bounded `LruCache`.
- Row name bounds must hug the glyphs (`wrapContentWidth`), or the flight scales by row width.
- Bubble rise: animate the list's scroll when rows are added, rather than animating the bubble itself.
