package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

data class EngineImportResult(
    val success: Boolean,
    val profile: EngineProfile? = null,
    val message: String
)

/**
 * Handles importing external UCI chess engine binaries (e.g., Stockfish 19 ARM64) or inspecting
 * OEX-compatible engine APKs via Android's zero-permission Storage Access Framework (SAF) and
 * PackageManager <queries>.
 *
 * Strictly does NOT load dynamic DEX/JAR/SO code into the app process (Play Policy compliant):
 * external engines are only ever executed as standalone child processes communicating over UCI pipes.
 */
object EngineInstaller {

    private fun enginesDir(context: Context): File =
        File(context.filesDir, "engines").apply { if (!exists()) mkdirs() }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        customDisplayName: String? = null
    ): EngineImportResult = withContext(Dispatchers.IO) {
        val displayName = customDisplayName?.takeIf { it.isNotBlank() }
            ?: queryDisplayName(context, uri)
            ?: "engine_${System.currentTimeMillis()}"

        val isApkOrZip = displayName.lowercase().endsWith(".apk") ||
            displayName.lowercase().endsWith(".zip")

        return@withContext if (isApkOrZip) {
            importFromApkOrZip(context, uri, displayName)
        } else {
            importRawBinary(context, uri, displayName)
        }
    }

    private suspend fun importRawBinary(
        context: Context,
        uri: Uri,
        displayName: String
    ): EngineImportResult {
        val safeName = sanitizeFilename(displayName)
        val outFile = File(enginesDir(context), safeName)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: return EngineImportResult(false, message = "No se pudo abrir el archivo seleccionado.")

            val elfInfo = inspectElfHeader(outFile)
            outFile.setExecutable(true, false)

            if (!elfInfo.isElf) {
                // Keep file removed if clearly not a binary
                outFile.delete()
                return EngineImportResult(
                    success = false,
                    message = "El archivo '$displayName' no es un binario ELF ejecutable (ni APK/ZIP). Sube un binario Stockfish ARM64 o un APK OEX."
                )
            }

            val baseProfile = EngineProfile(
                id = "ext_${UUID.randomUUID().toString().take(8)}",
                name = displayName.substringBeforeLast('.').replace('_', ' ').replace('-', ' '),
                author = "Externo UCI",
                kind = EngineKind.EXTERNAL_BINARY,
                binaryPath = outFile.absolutePath,
                abi = elfInfo.archLabel,
                hashMb = 128,
                threads = 2,
                ponder = false
            )

            return probeAndFinalize(baseProfile, elfInfo.archLabel)
        } catch (e: Exception) {
            return EngineImportResult(false, message = "Error importando binario: ${e.message}")
        }
    }

    private suspend fun importFromApkOrZip(
        context: Context,
        uri: Uri,
        displayName: String
    ): EngineImportResult {
        val supportedAbis = Build.SUPPORTED_ABIS.toList()
        val tempCandidates = mutableListOf<Triple<String, String, File>>() // entryName, abi, file

        try {
            val destFolder = File(enginesDir(context), "pkg_${UUID.randomUUID().toString().take(8)}")
            destFolder.mkdirs()

            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        val isNativeCandidate = !entry.isDirectory && (
                            name.startsWith("lib/") &&
                                (name.endsWith(".so") || name.contains("stockfish", ignoreCase = true) ||
                                    name.contains("engine", ignoreCase = true) || name.contains("uci", ignoreCase = true))
                            ) || (!entry.isDirectory && name.startsWith("assets/") &&
                            (name.contains("stockfish", ignoreCase = true) || name.endsWith(".bin")))

                        if (isNativeCandidate) {
                            val parts = name.split('/')
                            val abi = if (name.startsWith("lib/") && parts.size >= 3) parts[1] else "unknown"
                            val baseName = sanitizeFilename(parts.last())
                            val target = File(destFolder, "${abi}_$baseName")
                            FileOutputStream(target).use { out ->
                                zip.copyTo(out, bufferSize = 32 * 1024)
                            }
                            if (inspectElfHeader(target).isElf) {
                                target.setExecutable(true, false)
                                tempCandidates.add(Triple(name, abi, target))
                            } else {
                                target.delete()
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: return EngineImportResult(false, message = "No se pudo leer el archivo APK/ZIP.")

            if (tempCandidates.isEmpty()) {
                destFolder.deleteRecursively()
                return EngineImportResult(
                    success = false,
                    message = "No se encontraron binarios nativos ELF (lib/arm64-v8a o lib/armeabi-v7a) dentro de '$displayName'."
                )
            }

            // Rank candidates by matching device ABI and containing "stockfish" or "engine"
            val best = tempCandidates.maxByOrNull { (entryName, abi, file) ->
                var score = 0
                val abiRank = supportedAbis.indexOf(abi)
                if (abiRank != -1) score += (10 - abiRank) * 100
                if (entryName.contains("stockfish", ignoreCase = true)) score += 60
                if (entryName.contains("engine", ignoreCase = true)) score += 40
                if (entryName.contains("64", ignoreCase = true)) score += 20
                if (file.length() > 500_000L) score += 10
                score
            }!!

            val elfInfo = inspectElfHeader(best.third)
            // Cleanup non-selected extracted binaries
            tempCandidates.forEach { if (it.third != best.third) it.third.delete() }

            val friendlyName = displayName.substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .ifBlank { best.third.name }

            val baseProfile = EngineProfile(
                id = "apk_${UUID.randomUUID().toString().take(8)}",
                name = friendlyName,
                author = "APK ${best.second}",
                kind = EngineKind.OEX_APK,
                binaryPath = best.third.absolutePath,
                abi = "${best.second} (${elfInfo.archLabel})",
                hashMb = 128,
                threads = 2,
                ponder = false
            )

            return probeAndFinalize(baseProfile, elfInfo.archLabel)
        } catch (e: Exception) {
            return EngineImportResult(false, message = "Error extrayendo APK: ${e.message}")
        }
    }

    private suspend fun probeAndFinalize(
        baseProfile: EngineProfile,
        archLabel: String
    ): EngineImportResult {
        val testSession = ExternalUciEngine(baseProfile)
        val logs = mutableListOf<String>()
        val ok = testSession.initialize { _, text -> logs.add(text) }
        val finalName = testSession.detectedName.ifBlank { baseProfile.name }
        val finalAuthor = testSession.detectedAuthor.ifBlank { baseProfile.author }
        testSession.shutdown()

        return if (ok) {
            val verified = baseProfile.copy(
                name = finalName,
                author = finalAuthor,
                status = EngineStatus.READY,
                diagnosticNote = "UCI verificado ($archLabel). Listo para jugar, duelos y análisis."
            )
            EngineImportResult(
                success = true,
                profile = verified,
                message = "Motor '$finalName' instalado y verificado (UCI OK)."
            )
        } else {
            val lastErr = logs.lastOrNull { it.contains("Permission", true) || it.contains("denied", true) || it.contains("exec", true) }
                ?: logs.lastOrNull()
                ?: "No respondió 'uciok'."
            val isWxBlocked = lastErr.contains("Permission denied", true) || lastErr.contains("error=13", true)
            val diagnostic = if (isWxBlocked) {
                "Android 10+ (W^X) bloquea ejecutar binarios desde almacenamiento interno privado. Instala el motor como APK OEX (nativeLibraryDir) y pulsa 'Buscar APKs OEX', o usa el Motor Integrado UCI."
            } else {
                "Registrado ($archLabel), pero falló la prueba UCI: $lastErr"
            }
            val registered = baseProfile.copy(
                name = finalName,
                author = finalAuthor,
                status = EngineStatus.ERROR,
                diagnosticNote = diagnostic
            )
            EngineImportResult(
                success = true,
                profile = registered,
                message = diagnostic
            )
        }
    }

    /**
     * Scans installed Open Exchange (OEX) chess engine APKs safely via PackageManager <queries>.
     */
    fun scanInstalledOexEngines(context: Context): List<EngineProfile> {
        val pm = context.packageManager
        val discovered = mutableListOf<EngineProfile>()
        val actions = listOf(
            "intent.chess.provider.ENGINE",
            "com.kalab.chess.enginesupport.CHECK_ENGINE"
        )
        val seenPaths = mutableSetOf<String>()

        for (action in actions) {
            val intent = Intent(action)
            val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
            }

            for (ri in matches) {
                val appInfo = ri.activityInfo?.applicationInfo ?: continue
                val nativeDir = appInfo.nativeLibraryDir ?: continue
                val dir = File(nativeDir)
                if (!dir.exists()) continue
                val label = ri.loadLabel(pm).toString()
                val files = dir.listFiles().orEmpty()
                for (f in files) {
                    if (f.isFile && seenPaths.add(f.absolutePath)) {
                        discovered.add(
                            EngineProfile(
                                id = "oex_${f.name.hashCode().toUInt()}",
                                name = "$label (${f.name})",
                                author = appInfo.packageName,
                                kind = EngineKind.OEX_APK,
                                binaryPath = f.absolutePath,
                                packageName = appInfo.packageName,
                                abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
                                hashMb = 128,
                                threads = 2,
                                ponder = false,
                                status = EngineStatus.READY,
                                diagnosticNote = "Detectado vía OEX desde ${appInfo.packageName}"
                            )
                        )
                    }
                }
            }
        }
        return discovered
    }

    private data class ElfInfo(val isElf: Boolean, val archLabel: String)

    private fun inspectElfHeader(file: File): ElfInfo {
        if (!file.exists() || file.length() < 20) return ElfInfo(false, "desconocido")
        return try {
            val header = ByteArray(20)
            file.inputStream().use { it.read(header) }
            val isElf = header[0] == 0x7F.toByte() &&
                header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            if (!isElf) return ElfInfo(false, "no-ELF")
            val is64 = header[4].toInt() == 2
            val eMachine = (header[18].toInt() and 0xFF) or ((header[19].toInt() and 0xFF) shl 8)
            val arch = when (eMachine) {
                183 -> "arm64-v8a"
                40 -> "armeabi-v7a"
                62 -> "x86_64"
                3 -> "x86"
                else -> if (is64) "ELF64" else "ELF32"
            }
            ElfInfo(true, arch)
        } catch (_: Exception) {
            ElfInfo(false, "ilegible")
        }
    }

    private fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64).ifBlank { "uci_engine" }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
