package com.inktalk.ime.keyboard

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RimeNativeContractTest {
    @Test
    fun kotlinAndJniUseGenerationScopedRuntimeHandles() {
        val kotlin = File(
            "src/main/java/com/inktalk/ime/keyboard/LibrimePinyinEngine.kt",
        ).readText()
        val native = File("src/main/cpp/inktalk_rime_jni.cpp").readText()

        assertTrue(kotlin.contains("nativeHandle: Long"))
        assertTrue(kotlin.contains("requestId: Long"))
        assertTrue(kotlin.contains("external fun initialize("))
        assertTrue(kotlin.contains("): Long"))
        assertTrue(kotlin.contains("external fun shutdown(nativeHandle: Long)"))
        assertTrue(kotlin.contains("MessageDigest.getInstance(\"SHA-256\")"))
        assertTrue(native.contains("JNIEXPORT jlong JNICALL"))
        assertTrue(native.contains("jlong generation"))
        assertTrue(native.contains("jlong request_id"))
        assertTrue(native.contains("g_latest_request_id"))
        assertTrue(native.contains("generation != static_cast<jlong>(g_generation)"))
    }

    @Test
    fun nativeBuildPinsPermissiveCoreAndSixteenKilobytePages() {
        val cmake = File("src/main/cpp/CMakeLists.txt").readText()

        assertTrue(cmake.contains("33e78140250125871856cdc5b42ddc6a5fcd3cd4"))
        assertTrue(cmake.contains("1.89.0"))
        assertTrue(cmake.contains("BUILD_MERGED_PLUGINS OFF"))
        assertTrue(cmake.contains("ENABLE_EXTERNAL_PLUGINS OFF"))
        assertTrue(cmake.contains("max-page-size=16384"))
        assertFalse(cmake.contains("librime-octagram"))
        assertFalse(cmake.contains("librime-lua"))
        assertFalse(cmake.contains("librime-predict"))
    }
}
