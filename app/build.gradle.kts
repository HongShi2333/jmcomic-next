import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.Remapper
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

val versionProps = Properties().apply {
    val file = rootProject.file("version.properties")
    if (file.exists()) {
        file.inputStream().use(::load)
    }
}

val versionCodeProp = versionProps.getProperty("VERSION_CODE", "1").toIntOrNull()
val versionNameProp: String = versionProps.getProperty("VERSION_NAME", "1.1.0")

fun getGitHash() = providers
    .exec {
        commandLine("git", "rev-parse", "--short", "HEAD")
        isIgnoreExitValue = true
    }
    .standardOutput
    .asText
    .map {
        it.trim().ifBlank { "unknown" }
    }
    .getOrElse("unknown")


// Keep standard functional interfaces in the SDK's parsers and HTTP code.
// Only these two classes use BiConsumer and Supplier as future callbacks in 1.1.13.
abstract class JmSdkFutureBackport : AsmClassVisitorFactory<InstrumentationParameters.None> {
    override fun isInstrumentable(classData: ClassData): Boolean =
        classData.className.startsWith("io.github.jukomu.jmcomic.core.")

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor {
        val futureCallbacks = classContext.currentClassData.className in setOf(
            "io.github.jukomu.jmcomic.core.JmComic",
            "io.github.jukomu.jmcomic.core.client.AbstractJmClient",
        )
        val remapper = object : Remapper(Opcodes.ASM9) {
            override fun map(internalName: String): String = when (internalName) {
                "java/util/concurrent/CompletableFuture",
                "java/util/concurrent/CompletionException",
                "java/util/concurrent/CompletionStage" -> "java8/${internalName.removePrefix("java/")}"
                "java/util/function/BiConsumer",
                "java/util/function/Supplier" ->
                    if (futureCallbacks) "java8/${internalName.removePrefix("java/")}" else internalName
                else -> internalName
            }
        }
        return ClassRemapper(nextClassVisitor, remapper)
    }
}

androidComponents {
    onVariants { variant ->
        variant.instrumentation.transformClassesWith(JmSdkFutureBackport::class.java, InstrumentationScope.ALL) {}
        val hash = getGitHash()
        val variantSuffix = if (variant.buildType == "debug") "_android5-debug" else ""
        variant.outputs.forEach { output ->
            if (output is com.android.build.api.variant.impl.VariantOutputImpl) {
                output.outputFileName.set("jm-mobile_v${versionNameProp}_${hash}${variantSuffix}.apk")
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

android {
    namespace = "com.par9uet.jm"
    compileSdk = 36

    defaultConfig {
        applicationId = "jmcomicoi.net"
        // Android 5.0 Lollipop is API 21.
        minSdk = 21
        targetSdk = 35
        versionCode = versionCodeProp
        versionName = versionNameProp

        // testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".codexverify"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

composeCompiler {}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)
    implementation(libs.streamsupport.cfuture)
    implementation(libs.androidx.work.runtime.ktx.android5)
    ksp(libs.androidx.room.compiler.android5)
    implementation(libs.androidx.core.ktx.android5)
    implementation(libs.androidx.lifecycle.runtime.ktx.android5)
    implementation(libs.androidx.lifecycle.runtime.compose.android5)
    implementation(libs.androidx.activity.compose.android5)
    implementation(libs.androidx.biometric)
    implementation(platform(libs.androidx.compose.bom.android5))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.runtime.ktx.android5)
    implementation(libs.androidx.navigation.compose.android5)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.coil.compose)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.retrofit.converter.scalars)
    implementation(libs.material.icons.extended.android5)
    implementation(libs.koin.androidx.compose.android5)
    implementation(libs.koin.androidx.compose.navigation.android5)
    implementation(libs.koin.androidx.workmanager.android5)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.paging3.runtime.android5)
    implementation(libs.paging3.compose.android5)
    implementation(libs.kizitonwose.calendar.android5)
    implementation(libs.androidx.room.runtime.android5)
    implementation(libs.androidx.room.ktx.android5)
    implementation(libs.androidx.room.paging.android5)
    implementation(libs.jmcomic.api)
    implementation(libs.jmcomic.core) {
        exclude(group = "io.github.darkxanter", module = "webp-imageio")
    }
    implementation(libs.jmcomic.android.support)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom.android5))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
