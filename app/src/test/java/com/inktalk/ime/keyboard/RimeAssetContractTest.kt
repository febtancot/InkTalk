package com.inktalk.ime.keyboard

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RimeAssetContractTest {
    @Test
    fun schemaEnablesSentenceButKeepsLearningInInkTalksClearableStore() {
        val schema = File("src/main/assets/rime/inktalk_pinyin.schema.yaml").readText()
        val defaults = File("src/main/assets/rime/default.yaml").readText()

        assertTrue(defaults.contains("schema: inktalk_pinyin"))
        assertTrue(schema.contains("dictionary: inktalk_pinyin"))
        assertTrue(schema.contains("enable_sentence: true"))
        assertTrue(schema.contains("enable_user_dict: false"))
        assertTrue(schema.contains("table_translator@custom_phrase"))
        assertTrue(schema.contains("user_dict: custom_phrase"))
    }

    @Test
    fun generatedDictionaryRetainsPinnedAospSourceAndSpacedSyllables() {
        val dictionary = File("src/main/assets/rime/inktalk_pinyin.dict.yaml").readText()

        assertTrue(dictionary.contains("49aebad1c1cfbbcaa9288ffed5161e79e57c3679"))
        assertTrue(dictionary.contains("408700f28a56091fa07f3b849a0f134fbfc71e6b2ae9b3f52973a5b076f599ff"))
        assertTrue(dictionary.contains("你好\tni hao\t"))
        assertTrue(dictionary.contains("我们\two men\t"))
        assertTrue(dictionary.lineSequence().count() > 65_000)
    }

    @Test
    fun completeNativeLicenseBundleIsPackagedAndLinkedFromSettings() {
        val licenses = File(
            "src/main/assets/third_party_licenses/THIRD_PARTY_LICENSES.txt",
        ).readText()
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val settings = File("src/main/res/layout/activity_settings.xml").readText()

        listOf(
            "librime",
            "Boost 1.89.0",
            "yaml-cpp",
            "LevelDB",
            "marisa-trie",
            "OpenCC",
            "RapidJSON",
            "darts-clone",
            "utf8cpp",
            "Android NDK toolchain notices",
        ).forEach { component -> assertTrue(licenses.contains(component)) }
        val rapidJsonSection = licenses
            .substringAfter("RapidJSON - MIT")
            .substringBefore("Android NDK toolchain notices")
        assertTrue(
            rapidJsonSection.contains(
                "Copyright (C) 2015 THL A29 Limited, a Tencent company, and Milo Yip.",
            ),
        )
        assertTrue(
            rapidJsonSection.contains(
                "Permission is hereby granted, free of charge, to any person obtaining a copy",
            ),
        )
        assertTrue(
            rapidJsonSection.contains(
                "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND",
            ),
        )
        assertTrue(manifest.contains(".settings.ThirdPartyLicensesActivity"))
        assertTrue(settings.contains("@+id/btnThirdPartyLicenses"))
    }

    @Test
    fun deploymentRepairsMissingCorruptAndObsoleteAssetsWithoutFollowingSymlinks() {
        val root = Files.createTempDirectory("inktalk-rime-assets").toFile()
        val external = Files.createTempDirectory("inktalk-rime-external").toFile()
        try {
            val contents = linkedMapOf(
                "default.yaml" to "default-v2",
                "schemas/inktalk.schema.yaml" to "schema-v2",
            )
            val expected = contents.mapValues { (_, text) ->
                val source = root.resolve("digest-source").apply { writeText(text) }
                RimeAssetDeployment.sha256(source).also { source.delete() }
            }
            val markerName = ".inktalk-rime-version"
            root.resolve(markerName).writeText("matching-marker")
            root.resolve("default.yaml").writeText("damaged")
            root.resolve("obsolete.dict.yaml").writeText("removed-from-apk")
            val schemas = root.resolve("schemas").apply { mkdirs() }
            val outsideFile = external.resolve("must-stay.txt").apply { writeText("user-data") }
            Files.createSymbolicLink(schemas.resolve("escaped").toPath(), external.toPath())

            assertFalse(RimeAssetDeployment.isExactAssetSet(root, expected, markerName))
            RimeAssetDeployment.repair(root, expected, markerName) { path ->
                ByteArrayInputStream(contents.getValue(path).toByteArray())
            }

            assertTrue(RimeAssetDeployment.isExactAssetSet(root, expected, markerName))
            assertEquals("default-v2", root.resolve("default.yaml").readText())
            assertEquals("schema-v2", root.resolve("schemas/inktalk.schema.yaml").readText())
            assertFalse(root.resolve("obsolete.dict.yaml").exists())
            assertFalse(schemas.resolve("escaped").exists())
            assertEquals("user-data", outsideFile.readText())
        } finally {
            root.deleteRecursively()
            external.deleteRecursively()
        }
    }
}
