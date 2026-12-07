# v1.0.1 · reliability

No telemetry (ADR-003). Watch on the owner's phone: crashes (`adb logcat -b crash`), slow inbox (re-measure with the PERF patch idea in `decisions/sde/bubble-sms-app.md`), and any back-swipe glitch on ColorOS. If one appears, the back-swipe commit can be reverted on its own.
