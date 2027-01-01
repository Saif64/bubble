import com.android.build.api.artifact.SingleArtifact
import org.gradle.process.ExecOperations
import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Room schemas are exported so every database change ships with a reviewable migration.
room {
    schemaDirectory("$projectDir/schemas")
}

// Approved screenshot goldens live with the tests so every PR shows UI changes (ADR-004).
roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

/** Fails the build if a merged manifest (ours or a dependency's) requests INTERNET. See ADR-003. */
abstract class CheckNoInternetPermission : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @TaskAction
    fun check() {
        if ("android.permission.INTERNET" in mergedManifest.get().asFile.readText()) {
            throw GradleException("$name: manifest requests android.permission.INTERNET; Bubble must never go online (ADR-003)")
        }
    }
}

/** Builds the Rust code (ADR-017): a library for each of Android's [targets], or one for this computer without any. */
abstract class CargoBuild
    @Inject
    constructor(
        private val exec: ExecOperations,
    ) : DefaultTask() {
        @get:InputFiles
        @get:PathSensitive(PathSensitivity.RELATIVE)
        abstract val sources: ConfigurableFileCollection

        @get:Internal
        abstract val crate: DirectoryProperty

        /** Android's name for each kind of processor, and Rust's. */
        @get:Input
        abstract val targets: MapProperty<String, String>

        @get:Internal
        abstract val ndk: DirectoryProperty

        @get:OutputDirectory
        abstract val libraries: DirectoryProperty

        @TaskAction
        fun build() {
            val out = libraries.get().asFile.apply { deleteRecursively() }
            if (targets.get().isEmpty()) cargo(null).copyTo(out.resolve(System.mapLibraryName("bubble")))
            targets.get().forEach { (abi, target) -> cargo(target).copyTo(out.resolve("$abi/libbubble.so")) }
        }

        private fun cargo(target: String?): File {
            val home = System.getProperty("user.home")
            // Android Studio starts Gradle without the shell's PATH.
            val cargo = File(home, ".cargo/bin/cargo").takeIf(File::exists)?.path ?: "cargo"
            // No path on this computer ends up in the library.
            val flags = mutableListOf("--remap-path-prefix=$home=~")
            exec.exec {
                workingDir = crate.get().asFile
                commandLine(cargo, "build", "--release", "--locked")
                if (target != null) {
                    args("--target", target)
                    val clang = target.replace("armv7-linux", "armv7a-linux") + "33-clang"
                    val prebuilt = ndk.get().asFile.resolve("toolchains/llvm/prebuilt").listFiles()!!.single { it.isDirectory }
                    environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_LINKER", prebuilt.resolve("bin/$clang"))
                    // Phones with 16 KB memory pages can't load a library laid out for smaller ones.
                    flags += "-Clink-arg=-Wl,-z,max-page-size=16384"
                }
                environment("RUSTFLAGS", flags.joinToString(" "))
            }
            val built = crate.get().dir("target/${target.orEmpty()}/release").asFile
            return built.resolve(if (target == null) System.mapLibraryName("bubble") else "libbubble.so")
        }
    }

val rustTargets =
    mapOf("arm64-v8a" to "aarch64-linux-android", "armeabi-v7a" to "armv7-linux-androideabi", "x86_64" to "x86_64-linux-android")

tasks.withType<CargoBuild>().configureEach {
    crate = rootProject.layout.projectDirectory.dir("rust")
    sources.from(crate.map { rust -> rust.asFileTree.matching { exclude("target") } })
    // The words on the screens (rust/build.rs).
    sources.from(layout.projectDirectory.file("src/main/res/values/strings.xml"))
}

/** The same code for the JVM tests. */
val cargoForTests =
    tasks.register<CargoBuild>("cargoForTests") {
        libraries = layout.buildDirectory.dir("rustForTests")
    }

androidComponents {
    onVariants { variant ->
        val cargo =
            tasks.register<CargoBuild>("cargo${variant.name.replaceFirstChar { it.uppercase() }}") {
                targets = rustTargets
                ndk = sdkComponents.ndkDirectory
            }
        variant.sources.jniLibs?.addGeneratedSourceDirectory(cargo, CargoBuild::libraries)
        val gate = tasks.register<CheckNoInternetPermission>("check${variant.name.replaceFirstChar { it.uppercase() }}NoInternet") {
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
        }
        tasks.named("check") { dependsOn(gate) }
    }
}

// Release signing (ADR-003). Values come from BUBBLE_* environment variables (CI) or a gitignored
// keystore.properties at the repo root (local). If any of the four is missing the release build stays
// unsigned, so debug builds and CI need no key.
val keystoreProperties = providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties"))
    .asText.map { text -> Properties().apply { load(text.reader()) } }

fun signingValue(env: String, property: String): String? =
    (providers.environmentVariable(env).orNull ?: keystoreProperties.orNull?.getProperty(property))
        ?.takeIf { it.isNotBlank() }

android {
    namespace = "io.github.saif64.bubble"
    // Compose 1.13 needs API 37.1 (a minor SDK release) to compile against.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "io.github.saif64.bubble"
        minSdk = 33
        targetSdk = 37
        versionCode = 21000
        versionName = "2.10.0"
        ndk { abiFilters += rustTargets.keys }
    }

    signingConfigs {
        val storeFile = signingValue("BUBBLE_KEYSTORE_FILE", "storeFile")
        val storePassword = signingValue("BUBBLE_KEYSTORE_PASSWORD", "storePassword")
        val keyAlias = signingValue("BUBBLE_KEY_ALIAS", "keyAlias")
        val keyPassword = signingValue("BUBBLE_KEY_PASSWORD", "keyPassword")
        if (storeFile != null && storePassword != null && keyAlias != null && keyPassword != null) {
            create("release") {
                this.storeFile = rootProject.file(storeFile)
                this.storePassword = storePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.dependsOn(cargoForTests)
            it.systemProperty("java.library.path", cargoForTests.get().libraries.get().asFile.path)
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.icons.lucide)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    // Applies the baseline profiles (ours and the libraries') to a sideloaded install (v2.5.1).
    implementation(libs.profileinstaller)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
