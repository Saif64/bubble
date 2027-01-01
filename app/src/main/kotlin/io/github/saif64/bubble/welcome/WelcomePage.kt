package io.github.saif64.bubble.welcome

import io.github.saif64.bubble.Route
import io.github.saif64.bubble.openAppInfo
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import kotlinx.coroutines.flow.StateFlow

/** Asking to be the phone's SMS app. */
internal class SmsRoleAsk(
    /**
     * Android 13+ blocks the SMS role for apps installed from a file until "Allow restricted settings" is on. The
     * request then just comes back without the role, so after one, the welcome screen explains the way out.
     */
    val blocked: StateFlow<Boolean>,
    val ask: () -> Unit,
)

/** Before Bubble is the phone's SMS app, and once it no longer is; what they look like is `rust/src/app/welcome.rs`. */
internal class WelcomePage(
    screens: Screens,
    route: Route,
) : Page(screens, route, if (route == Route.NotDefault) Kind.NotDefault else Kind.Welcome) {
    override fun start() {
        if (kind == Kind.Welcome) show(screens.role.blocked) { record(it) }
    }

    override fun said(
        what: Int,
        with: Answer,
    ) {
        if (what == 0) screens.role.ask() else openAppInfo(activity)
    }
}
