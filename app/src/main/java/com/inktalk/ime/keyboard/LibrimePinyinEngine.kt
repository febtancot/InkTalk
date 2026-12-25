package com.inktalk.ime.keyboard

import android.content.Context
import android.util.Log
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

/**
 * Experimental offline librime adapter. Native/library/config failures are fail-closed: [create]
 * returns null and InkTalk keeps the bundled TSV engine active.
 */
class LibrimePinyinEngine private constructor(
    private val consumptionResolver: PinyinEngine?,
    private val customPhraseRows: List<String>,
    private val nativeHandle: Long,
) : PinyinEngine {
    private val lock = Any()
    private var closed = false
    private var cachedRaw = ""
    private var cachedCandidates: List<PinyinCandidate> = emptyList()

    override fun query(rawPinyin: String, pageIndex: Int, pageSize: Int): PinyinResult =
        synchronized(lock) {
            check(!closed) { "librime engine is closed" }
            val normalized = PinyinLexicon.normalize(rawPinyin)
            if (normalized != cachedRaw) {
                cachedRaw = normalized
                cachedCandidates = if (normalized.isEmpty()) {
                    emptyList()
                } else {
                    val candidateTexts = LibrimeNativeBridge.query(
                        nativeHandle,
                        normalized,
                        MAX_CANDIDATES,
                    )
                        ?.toList()
                        ?.distinct()
                        ?: error("librime query failed")
                    val fallbackCandidates = consumptionResolver
                        ?.query(normalized, pageIndex = 0, pageSize = MAX_CANDIDATES)
                        ?.candidates
                        .orEmpty()
                    val boundaryCandidates = fallbackCandidates +
                        RimeCustomPhraseBuilder.candidatesForInput(
                            normalized,
                            customPhraseRows,
                        )
                    val safeFallbackCandidates = PinyinCandidateConsumption.resolve(
                        rawPinyin = normalized,
                        candidateTexts = boundaryCandidates.map(PinyinCandidate::text).distinct(),
                        fallbackCandidates = boundaryCandidates,
                    ).filter { candidate -> candidate.consumedRawChars > 0 }
                    val resolved = PinyinCandidateConsumption.resolve(
                        rawPinyin = normalized,
                        candidateTexts = candidateTexts,
                        fallbackCandidates = boundaryCandidates,
                    ).filter { candidate -> candidate.consumedRawChars > 0 }
                    (resolved + safeFallbackCandidates).distinctBy(PinyinCandidate::text)
                }
            }
            val safePage = pageIndex.coerceAtLeast(0)
            val safeSize = pageSize.coerceAtLeast(0)
            val offset = safePage.toLong() * safeSize.toLong()
            val page = if (
                safeSize == 0 ||
                offset >= cachedCandidates.size.toLong() ||
                offset > Int.MAX_VALUE.toLong()
            ) {
                emptyList()
            } else {
                cachedCandidates.drop(offset.toInt()).take(safeSize)
            }
            PinyinResult(
                rawPinyin = rawPinyin,
                normalizedPinyin = normalized,
                candidates = page,
                pageIndex = safePage,
                pageSize = safeSize,
                totalCandidateCount = cachedCandidates.size,
            )
        }

    override fun recordSelection(rawPinyin: String, candidate: PinyinCandidate) {
        // InkTalk owns learning in PinyinLearningStore so its switch and clear action are complete.
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            cachedCandidates = emptyList()
            LibrimeNativeBridge.shutdown(nativeHandle)
        }
    }

    companion object {
        private const val TAG = "InkTalkRime"
        private const val ASSET_DIRECTORY = "rime"
        private const val SCHEMA_ID = "inktalk_pinyin"
        private const val MAX_CANDIDATES = 128
        private const val ASSET_MARKER = ".inktalk-rime-version"

        private data class BundledAsset(
            val assetPath: String,
            val relativePath: String,
            val sha256: String,
        )

        private data class BundledAssetManifest(
            val assets: List<BundledAsset>,
            val fingerprint: String,
        )

        fun create(
            context: Context,
            preferredTerms: Set<String> = emptySet(),
            consumptionResolver: PinyinEngine? = null,
        ): LibrimePinyinEngine? {
            if (!LibrimeNativeBridge.load()) return null
            var nativeHandle = 0L
            val nativeRequestId = NEXT_NATIVE_REQUEST_ID.getAndIncrement()
            LATEST_NATIVE_REQUEST_ID.set(nativeRequestId)
            return runCatching {
                synchronized(RUNTIME_PREPARATION_LOCK) {
                    check(LATEST_NATIVE_REQUEST_ID.get() == nativeRequestId) {
                        "A newer librime initialization superseded this request"
                    }
                    val sharedDirectory = context.filesDir.resolve("rime-shared")
                    val userDirectory = context.filesDir.resolve("rime-user")
                    deployAssets(context, sharedDirectory)
                    if (!userDirectory.exists() && !userDirectory.mkdirs()) {
                        error("Unable to create librime user directory")
                    }
                    val customPhraseRows = writeCustomPhrases(
                        sharedDirectory,
                        userDirectory,
                        preferredTerms,
                    )
                    check(LATEST_NATIVE_REQUEST_ID.get() == nativeRequestId) {
                        "A newer librime initialization superseded this request"
                    }
                    nativeHandle = LibrimeNativeBridge.initialize(
                        nativeRequestId,
                        sharedDirectory.absolutePath,
                        userDirectory.absolutePath,
                        SCHEMA_ID,
                    )
                    check(nativeHandle > 0L) { "librime initialization failed" }
                    LibrimePinyinEngine(consumptionResolver, customPhraseRows, nativeHandle)
                }
            }.onFailure { error ->
                Log.e(TAG, "Unable to start experimental librime engine", error)
                if (nativeHandle > 0L) LibrimeNativeBridge.shutdown(nativeHandle)
            }.getOrNull()
        }

        private fun deployAssets(context: Context, destination: File) {
            val marker = destination.resolve(ASSET_MARKER)
            val manifest = assetManifest(context)
            val expectedDigests = manifest.assets.associate { asset ->
                asset.relativePath to asset.sha256
            }
            if (
                marker.readTextOrNull() == manifest.fingerprint &&
                RimeAssetDeployment.isExactAssetSet(
                    destination = destination,
                    expectedDigests = expectedDigests,
                    markerName = ASSET_MARKER,
                )
            ) return

            RimeAssetDeployment.repair(
                destination = destination,
                expectedDigests = expectedDigests,
                markerName = ASSET_MARKER,
            ) { relativePath ->
                val asset = manifest.assets.first { it.relativePath == relativePath }
                context.assets.open(asset.assetPath)
            }
            check(
                RimeAssetDeployment.isExactAssetSet(
                    destination = destination,
                    expectedDigests = expectedDigests,
                    markerName = ASSET_MARKER,
                ),
            ) { "Unable to verify deployed librime assets" }
            RimeAssetDeployment.writeMarker(marker, manifest.fingerprint)
        }

        private fun assetManifest(context: Context): BundledAssetManifest {
            val deploymentDigest = MessageDigest.getInstance("SHA-256")
            val assets = collectAssetFiles(context, ASSET_DIRECTORY).sorted().map { assetPath ->
                val relativePath = assetPath.removePrefix("$ASSET_DIRECTORY/")
                require(relativePath != assetPath && relativePath.isNotBlank()) {
                    "Invalid bundled librime asset path: $assetPath"
                }
                val assetDigest = MessageDigest.getInstance("SHA-256")
                deploymentDigest.update(assetPath.toByteArray(Charsets.UTF_8))
                context.assets.open(assetPath).use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count > 0) {
                            deploymentDigest.update(buffer, 0, count)
                            assetDigest.update(buffer, 0, count)
                        }
                    }
                }
                BundledAsset(
                    assetPath = assetPath,
                    relativePath = relativePath,
                    sha256 = assetDigest.toHex(),
                )
            }
            return BundledAssetManifest(
                assets = assets,
                fingerprint = deploymentDigest.toHex(),
            )
        }

        private fun collectAssetFiles(context: Context, assetPath: String): List<String> {
            val children = context.assets.list(assetPath).orEmpty()
            if (children.isEmpty()) return listOf(assetPath)
            return children.flatMap { child -> collectAssetFiles(context, "$assetPath/$child") }
        }

        private fun writeCustomPhrases(
            sharedDirectory: File,
            userDirectory: File,
            preferredTerms: Set<String>,
        ): List<String> {
            val output = userDirectory.resolve("custom_phrase.txt")
            if (preferredTerms.isEmpty()) {
                output.writeText("")
                return emptyList()
            }
            val dictionary = sharedDirectory.resolve("inktalk_pinyin.dict.yaml")
            val matches = dictionary.useLines(Charsets.UTF_8) { lines ->
                RimeCustomPhraseBuilder.build(lines, preferredTerms)
            }
            output.writeText(matches.joinToString(separator = "\n", postfix = "\n"))
            return matches
        }

        private fun File.readTextOrNull(): String? = if (
            Files.isRegularFile(toPath(), LinkOption.NOFOLLOW_LINKS)
        ) {
            runCatching(::readText).getOrNull()
        } else {
            null
        }

        private fun MessageDigest.toHex(): String =
            digest().joinToString(separator = "") { byte -> "%02x".format(byte) }

        private val NEXT_NATIVE_REQUEST_ID = AtomicLong(1L)
        private val LATEST_NATIVE_REQUEST_ID = AtomicLong(0L)
        private val RUNTIME_PREPARATION_LOCK = Any()
    }

}

/** File-system reconciliation kept separate from AssetManager so corruption cases are testable. */
internal object RimeAssetDeployment {
    fun isExactAssetSet(
        destination: File,
        expectedDigests: Map<String, String>,
        markerName: String,
    ): Boolean {
        val normalizedExpected = normalizeExpected(expectedDigests) ?: return false
        if (
            Files.isSymbolicLink(destination.toPath()) ||
            !Files.isDirectory(destination.toPath(), LinkOption.NOFOLLOW_LINKS)
        ) return false

        val requiredDirectories = requiredDirectories(normalizedExpected.keys)
        val actualFiles = LinkedHashMap<String, String>()
        val validTree = inspectDirectory(
            root = destination,
            directory = destination,
            expectedPaths = normalizedExpected.keys,
            requiredDirectories = requiredDirectories,
            markerName = markerName,
            actualFiles = actualFiles,
        )
        return validTree && actualFiles == normalizedExpected
    }

    fun repair(
        destination: File,
        expectedDigests: Map<String, String>,
        markerName: String,
        openAsset: (String) -> InputStream,
    ) {
        val normalizedExpected = normalizeExpected(expectedDigests)
            ?: error("Invalid librime asset manifest")
        ensureRootDirectory(destination)
        pruneUnexpectedEntries(
            root = destination,
            directory = destination,
            expectedPaths = normalizedExpected.keys,
            requiredDirectories = requiredDirectories(normalizedExpected.keys),
            markerName = markerName,
        )
        normalizedExpected.forEach { (relativePath, expectedDigest) ->
            val target = resolveManagedPath(destination, relativePath)
            ensureParentDirectories(destination, target.parentFile ?: destination)
            val isCurrent = Files.isRegularFile(target.toPath(), LinkOption.NOFOLLOW_LINKS) &&
                runCatching { sha256(target) }.getOrNull() == expectedDigest
            if (!isCurrent) {
                if (
                    Files.exists(target.toPath(), LinkOption.NOFOLLOW_LINKS) &&
                    !Files.isRegularFile(target.toPath(), LinkOption.NOFOLLOW_LINKS)
                ) {
                    deleteEntry(target)
                }
                replaceAtomically(target) { temporary ->
                    openAsset(relativePath).use { input ->
                        temporary.outputStream().use(input::copyTo)
                    }
                }
            }
        }
        pruneUnexpectedEntries(
            root = destination,
            directory = destination,
            expectedPaths = normalizedExpected.keys,
            requiredDirectories = requiredDirectories(normalizedExpected.keys),
            markerName = markerName,
        )
    }

    fun writeMarker(marker: File, fingerprint: String) {
        marker.parentFile?.let(::ensureRootDirectory)
        if (
            Files.exists(marker.toPath(), LinkOption.NOFOLLOW_LINKS) &&
            !Files.isRegularFile(marker.toPath(), LinkOption.NOFOLLOW_LINKS)
        ) {
            deleteEntry(marker)
        }
        replaceAtomically(marker) { temporary -> temporary.writeText(fingerprint) }
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private fun normalizeExpected(expected: Map<String, String>): LinkedHashMap<String, String>? {
        val normalized = LinkedHashMap<String, String>()
        expected.toSortedMap().forEach { (path, digest) ->
            val validPath = path.isNotBlank() &&
                !File(path).isAbsolute &&
                '\\' !in path &&
                path.split('/').none { segment -> segment.isBlank() || segment == "." || segment == ".." }
            val validDigest = digest.length == 64 && digest.all { it in '0'..'9' || it in 'a'..'f' }
            if (!validPath || !validDigest) return null
            normalized[path] = digest
        }
        return normalized
    }

    private fun inspectDirectory(
        root: File,
        directory: File,
        expectedPaths: Set<String>,
        requiredDirectories: Set<String>,
        markerName: String,
        actualFiles: MutableMap<String, String>,
    ): Boolean {
        val children = directory.listFiles() ?: return false
        children.sortedBy(File::getName).forEach { child ->
            val relativePath = child.relativeTo(root).invariantSeparatorsPath
            if (directory == root && child.name == markerName) return@forEach
            if (Files.isSymbolicLink(child.toPath())) return false
            when {
                Files.isDirectory(child.toPath(), LinkOption.NOFOLLOW_LINKS) -> {
                    if (relativePath !in requiredDirectories) return false
                    if (
                        !inspectDirectory(
                            root,
                            child,
                            expectedPaths,
                            requiredDirectories,
                            markerName,
                            actualFiles,
                        )
                    ) return false
                }
                Files.isRegularFile(child.toPath(), LinkOption.NOFOLLOW_LINKS) -> {
                    if (relativePath !in expectedPaths) return false
                    actualFiles[relativePath] = runCatching { sha256(child) }.getOrElse { return false }
                }
                else -> return false
            }
        }
        return true
    }

    private fun pruneUnexpectedEntries(
        root: File,
        directory: File,
        expectedPaths: Set<String>,
        requiredDirectories: Set<String>,
        markerName: String,
    ) {
        directory.listFiles()?.forEach { child ->
            val relativePath = child.relativeTo(root).invariantSeparatorsPath
            if (directory == root && child.name == markerName) return@forEach
            when {
                Files.isSymbolicLink(child.toPath()) -> deleteEntry(child)
                Files.isDirectory(child.toPath(), LinkOption.NOFOLLOW_LINKS) -> {
                    if (relativePath !in requiredDirectories) {
                        deleteEntry(child)
                    } else {
                        pruneUnexpectedEntries(
                            root,
                            child,
                            expectedPaths,
                            requiredDirectories,
                            markerName,
                        )
                    }
                }
                relativePath !in expectedPaths -> deleteEntry(child)
            }
        }
    }

    private fun requiredDirectories(paths: Set<String>): Set<String> = buildSet {
        paths.forEach { path ->
            var prefix = ""
            path.substringBeforeLast('/', missingDelimiterValue = "")
                .split('/')
                .filter(String::isNotEmpty)
                .forEach { segment ->
                    prefix = if (prefix.isEmpty()) segment else "$prefix/$segment"
                    add(prefix)
                }
        }
    }

    private fun ensureRootDirectory(directory: File) {
        if (Files.isSymbolicLink(directory.toPath())) Files.delete(directory.toPath())
        if (Files.exists(directory.toPath(), LinkOption.NOFOLLOW_LINKS) &&
            !Files.isDirectory(directory.toPath(), LinkOption.NOFOLLOW_LINKS)
        ) {
            deleteEntry(directory)
        }
        if (!directory.exists() && !directory.mkdirs()) {
            error("Unable to create librime shared directory ${directory.absolutePath}")
        }
    }

    private fun ensureParentDirectories(root: File, parent: File) {
        val relative = parent.relativeTo(root).invariantSeparatorsPath
        if (relative == ".") return
        var current = root
        relative.split('/').forEach { segment ->
            current = current.resolve(segment)
            if (Files.isSymbolicLink(current.toPath())) Files.delete(current.toPath())
            if (Files.exists(current.toPath(), LinkOption.NOFOLLOW_LINKS) &&
                !Files.isDirectory(current.toPath(), LinkOption.NOFOLLOW_LINKS)
            ) {
                deleteEntry(current)
            }
            if (!current.exists() && !current.mkdir()) {
                error("Unable to create librime asset directory ${current.absolutePath}")
            }
        }
    }

    private fun resolveManagedPath(root: File, relativePath: String): File {
        val target = root.resolve(relativePath)
        val rootPath = root.canonicalFile.toPath()
        val targetPath = target.canonicalFile.toPath()
        check(targetPath.startsWith(rootPath)) { "Librime asset path escaped shared directory" }
        return target
    }

    private fun replaceAtomically(target: File, writer: (File) -> Unit) {
        val parent = target.parentFile ?: error("Missing parent for ${target.absolutePath}")
        val temporary = File.createTempFile(".${target.name}.", ".tmp", parent)
        try {
            writer(temporary)
            runCatching {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }.getOrElse {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            Files.deleteIfExists(temporary.toPath())
        }
    }

    private fun deleteEntry(entry: File) {
        if (
            !Files.isSymbolicLink(entry.toPath()) &&
            Files.isDirectory(entry.toPath(), LinkOption.NOFOLLOW_LINKS)
        ) {
            entry.listFiles()?.forEach(::deleteEntry)
        }
        Files.deleteIfExists(entry.toPath())
    }
}

internal object RimeCustomPhraseBuilder {
    private data class Reading(val code: String, val weight: Double)

    fun build(dictionaryLines: Sequence<String>, preferredTerms: Set<String>): List<String> {
        val cleanTerms = preferredTerms.filterTo(LinkedHashSet()) { term ->
            term.isNotBlank() && '\t' !in term && '\n' !in term && '\r' !in term
        }
        if (cleanTerms.isEmpty()) return emptyList()

        val exactReadings = HashMap<String, MutableList<Reading>>()
        val characterReadings = HashMap<Char, Reading>()
        dictionaryLines.forEach { line ->
            val columns = line.split('\t', limit = 3)
            if (columns.size < 2) return@forEach
            val text = columns[0]
            val code = columns[1].trim()
            if (text.isEmpty() || code.isEmpty()) return@forEach
            val weight = columns.getOrNull(2)?.toDoubleOrNull() ?: 1.0
            if (text in cleanTerms) {
                exactReadings.getOrPut(text, ::ArrayList) += Reading(code, weight)
            }
            if (text.length == 1 && code.none(Char::isWhitespace)) {
                val previous = characterReadings[text[0]]
                if (previous == null || weight > previous.weight) {
                    characterReadings[text[0]] = Reading(code, weight)
                }
            }
        }

        val rows = LinkedHashSet<String>()
        cleanTerms.forEach { term ->
            val exact = exactReadings[term].orEmpty().sortedByDescending(Reading::weight)
            if (exact.isNotEmpty()) {
                exact.forEach { reading ->
                    rows += "$term\t${reading.code.filter { it.isAsciiLetter() }}\t100"
                }
            } else {
                synthesizeReading(term, characterReadings)?.let { code ->
                    rows += "$term\t$code\t100"
                }
            }
        }
        return rows.toList()
    }

    fun candidatesForInput(rawPinyin: String, rows: List<String>): List<PinyinCandidate> {
        val inputLetters = rawPinyin.filter { it.isAsciiLetter() }.lowercase()
        val candidates = rows.mapNotNull { row ->
            val columns = row.split('\t', limit = 3)
            if (columns.size < 2) return@mapNotNull null
            val code = columns[1].filter { it.isAsciiLetter() }.lowercase()
            if (code.isEmpty() || !inputLetters.startsWith(code)) return@mapNotNull null
            PinyinCandidate(
                text = columns[0],
                consumedRawChars = rawCharsForLetters(rawPinyin, code.length),
            )
        }
        return PinyinCandidateConsumption.resolve(
            rawPinyin = rawPinyin,
            candidateTexts = candidates.map(PinyinCandidate::text).distinct(),
            fallbackCandidates = candidates,
        ).filter { it.consumedRawChars > 0 }
    }

    private fun synthesizeReading(
        term: String,
        characterReadings: Map<Char, Reading>,
    ): String? {
        val tokens = ArrayList<String>()
        val ascii = StringBuilder()

        fun flushAscii() {
            if (ascii.isNotEmpty()) {
                tokens += ascii.toString()
                ascii.clear()
            }
        }

        term.forEach { character ->
            when {
                character in 'a'..'z' || character in 'A'..'Z' ->
                    ascii.append(character.lowercaseChar())
                character.isWhitespace() || character == '-' || character == '_' -> flushAscii()
                else -> {
                    flushAscii()
                    val reading = characterReadings[character] ?: return null
                    tokens += reading.code
                }
            }
        }
        flushAscii()
        return tokens.takeIf(List<String>::isNotEmpty)?.joinToString("")
    }

    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    private fun rawCharsForLetters(rawPinyin: String, letterCount: Int): Int {
        var seen = 0
        var offset = 0
        while (offset < rawPinyin.length && seen < letterCount) {
            if (rawPinyin[offset].isAsciiLetter()) seen += 1
            offset += 1
        }
        while (offset < rawPinyin.length && rawPinyin[offset] in listOf('\'', '’', '‘', 'ʼ')) {
            offset += 1
        }
        return if (seen == letterCount) offset else 0
    }
}

internal object LibrimeNativeBridge {
    private const val LIBRARY_NAME = "inktalk_rime"
    @Volatile private var loaded: Boolean? = null

    fun load(): Boolean {
        loaded?.let { return it }
        return synchronized(this) {
            loaded ?: runCatching {
                System.loadLibrary(LIBRARY_NAME)
                true
            }.onFailure { error ->
                Log.w("InkTalkRime", "Experimental librime native library is unavailable", error)
            }.getOrDefault(false).also { loaded = it }
        }
    }

    @JvmStatic external fun initialize(
        requestId: Long,
        sharedDirectory: String,
        userDirectory: String,
        schemaId: String,
    ): Long

    @JvmStatic external fun query(
        nativeHandle: Long,
        rawPinyin: String,
        limit: Int,
    ): Array<String>?

    @JvmStatic external fun selectCandidate(
        nativeHandle: Long,
        rawPinyin: String,
        index: Int,
    ): Boolean

    @JvmStatic external fun shutdown(nativeHandle: Long)
}
