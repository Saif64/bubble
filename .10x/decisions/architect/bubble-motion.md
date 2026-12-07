# Motion (v1.1)
ADR-007. `design/Motion.kt` = the one spec; `design/Hero.kt` = three shared modifiers (picture, text, container); `MainActivity.AppScreens` owns the seekable transition; `BackStack.previous` is the swipe's destination. Failure mode: anything unknown at first frame falls back to today's behaviour (empty header until loaded).
