package net.meekorah.skat.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import net.meekorah.skat.pdf.PdfAttachment
import net.meekorah.skat.protocol.ResumeError
import net.meekorah.skat.protocol.TableResume
import net.meekorah.skat.table.Definition
import net.meekorah.skat.table.DefinitionError
import net.meekorah.skat.table.DefinitionLoader
import net.meekorah.skat.table.EnterResult
import net.meekorah.skat.table.GameInput
import net.meekorah.skat.table.GameResult
import net.meekorah.skat.table.TableEngine
import java.util.Locale

/** Screen state for the app. */
enum class Screen { SETUP, TABLE }

/** A loaded table definition together with its unchanged file bytes (embedded in the PDF). */
class LoadedDefinition(val bytes: ByteArray, val definition: Definition)

class SkatViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        const val STANDARD_ASSET = "skatordnung.json"
    }

    /** UI language used for definition texts. */
    val lang: String get() = Locale.getDefault().language

    // --- Definition ---
    private val standard: LoadedDefinition = app.assets.open(STANDARD_ASSET).use { it.readBytes() }
        .let { LoadedDefinition(it, DefinitionLoader.load(it)) }
    var loaded by mutableStateOf(standard)
        private set
    val isStandardDefinition: Boolean get() = loaded === standard
    /** Message of the last failed definition import, null if none. */
    var definitionError by mutableStateOf<String?>(null)
        private set

    fun loadDefinition(bytes: ByteArray) {
        try {
            val def = DefinitionLoader.load(bytes)
            loaded = LoadedDefinition(bytes, def)
            definitionError = null
            updatePlayerCount(playerCount)
        } catch (e: DefinitionError) {
            definitionError = e.message
        }
    }

    fun definitionReadFailed(message: String) { definitionError = message }

    fun useStandardDefinition() {
        loaded = standard
        definitionError = null
        updatePlayerCount(playerCount)
    }

    fun dismissDefinitionError() { definitionError = null }

    // --- Setup state ---
    var playerCount by mutableIntStateOf(3)
        private set
    /** Entered names; blank entries fall back to a localized default in [startGame]. */
    val playerNames = mutableStateListOf("", "", "")

    // --- Game state ---
    var screen by mutableStateOf(Screen.SETUP)
        private set
    var engine: TableEngine? = null
        private set
    /** Names used at the table (blank entries replaced by the localized default). */
    val players = mutableStateListOf<String>()
    /** Incremented after every change of the table so that Compose re-reads engine state. */
    var version by mutableIntStateOf(0)
        private set

    val results: List<GameResult> get() { version; return engine?.results.orEmpty() }
    val totals: List<Int> get() { version; return engine?.totals ?: List(players.size) { 0 } }
    val settlement: List<Int> get() { version; return engine?.settlement ?: List(players.size) { 0 } }
    val isSheetComplete: Boolean get() { version; return engine?.isSheetComplete ?: false }
    val nextGameNo: Int get() { version; return engine?.nextGameNo ?: 1 }

    // --- Setup actions ---

    fun updatePlayerCount(count: Int) {
        val def = loaded.definition
        val clamped = count.coerceIn(def.minPlayers, def.maxPlayers)
        playerCount = clamped
        while (playerNames.size < clamped) playerNames.add("")
        while (playerNames.size > clamped) playerNames.removeAt(playerNames.lastIndex)
    }

    fun setPlayerName(index: Int, name: String) {
        if (index in playerNames.indices) playerNames[index] = name
    }

    fun startGame(defaultName: (Int) -> String) {
        players.clear()
        for (i in 0 until playerCount) players.add(playerNames[i].trim().ifBlank { defaultName(i + 1) })
        engine = TableEngine(loaded.definition, players.toList(), lang)
        version++
        screen = Screen.TABLE
    }

    /** Message of the last failed attempt to continue a table from a PDF, null if none. */
    var resumeError by mutableStateOf<String?>(null)
        private set

    fun dismissResumeError() { resumeError = null }

    fun resumeFailed(message: String) { resumeError = message }

    /**
     * Continues a table from a Spielliste PDF (embedded definition and games). The table is recomputed
     * from the games, so a changed or inconsistent file is rejected.
     */
    fun resumeFromPdf(pdf: ByteArray) {
        try {
            PdfAttachment.init(getApplication())
            val files = try { PdfAttachment.extract(pdf) } catch (e: Exception) { throw ResumeError("Keine lesbare PDF-Datei: ${e.message}") }
            val t = TableResume.fromAttachments(files, lang)
            loaded = if (t.definitionBytes.contentEquals(standard.bytes)) standard else LoadedDefinition(t.definitionBytes, t.definition)
            updatePlayerCount(t.playerNames.size)
            for (i in t.playerNames.indices) playerNames[i] = t.playerNames[i]
            players.clear()
            players.addAll(t.playerNames)
            engine = t.engine
            definitionError = null
            resumeError = null
            version++
            screen = Screen.TABLE
        } catch (e: ResumeError) {
            resumeError = e.message
        }
    }

    fun backToSetup() {
        screen = Screen.SETUP
    }

    // --- Game entry ---

    /** Bit mask of the players taking part in the next game. */
    fun activeMask(): Int { version; return engine?.activeOf(nextGameNo) ?: 0 }

    fun dealer(): Int { version; return engine?.dealerOf(nextGameNo) ?: 0 }

    fun obligationMessages(): List<String> { version; return engine?.obligationMessages().orEmpty() }

    fun availableGameTypes() = engine?.availableGameTypes().orEmpty()

    fun fieldStatus(typeId: String, values: Map<String, Any>) = engine?.fieldStatus(typeId, values).orEmpty()

    fun preview(input: GameInput): EnterResult? = engine?.preview(input)

    fun addGame(input: GameInput): EnterResult? {
        val r = engine?.enter(input)
        if (r is EnterResult.Ok) version++
        return r
    }

    /** Data for the PDF scoresheet (without QR code; the export adds it). */
    fun sheetData(): net.meekorah.skat.pdf.SheetData? {
        val e = engine ?: return null
        return net.meekorah.skat.pdf.SheetData(loaded.definition, e.results, e.totals, e.settlement, players.size, e.sheetGames, lang, null)
    }
}
