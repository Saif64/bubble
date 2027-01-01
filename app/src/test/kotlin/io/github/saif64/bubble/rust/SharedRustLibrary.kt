package io.github.saif64.bubble.rust

import org.robolectric.config.AndroidConfigurer
import org.robolectric.internal.bytecode.InstrumentationConfiguration
import org.robolectric.internal.bytecode.Interceptors
import org.robolectric.internal.bytecode.ShadowProviders

/**
 * Robolectric loads the app again for its tests, but a native library loads only once per process. So those tests share
 * the [RustLibrary] and [RustScreens] of the plain ones. Named in `META-INF/services`.
 */
class SharedRustLibrary(
    shadowProviders: ShadowProviders,
) : AndroidConfigurer(shadowProviders) {
    override fun configure(
        builder: InstrumentationConfiguration.Builder,
        interceptors: Interceptors,
    ) {
        super.configure(builder, interceptors)
        listOf(RustLibrary::class, RustScreens::class, ScreenHost::class).forEach { builder.doNotAcquireClass(it.java.name) }
    }
}
