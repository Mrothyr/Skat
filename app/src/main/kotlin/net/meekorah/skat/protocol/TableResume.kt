package net.meekorah.skat.protocol

import net.meekorah.skat.table.Definition
import net.meekorah.skat.table.DefinitionError
import net.meekorah.skat.table.DefinitionLoader
import net.meekorah.skat.table.EnterResult
import net.meekorah.skat.table.GameInput
import net.meekorah.skat.table.TableEngine

/** A table restored from the data embedded in a Spielliste PDF, ready to be played on. */
class ResumedTable(
    /** The unchanged bytes of the definition file embedded in the PDF. */
    val definitionBytes: ByteArray,
    val definition: Definition,
    val playerNames: List<String>,
    val engine: TableEngine,
)

class ResumeError(message: String) : Exception(message)

/**
 * Restores a (possibly unfinished) table from the two attachments of a Spielliste PDF:
 * `tischdefinition.json` and `spielliste.xml` (spec section 12). The table is recomputed from the games;
 * the results claimed in the file must match, otherwise the file is rejected.
 */
object TableResume {
    const val DEFINITION_FILE = "tischdefinition.json"

    fun fromAttachments(files: Map<String, ByteArray>, lang: String): ResumedTable {
        val defBytes = files[DEFINITION_FILE] ?: throw ResumeError("Das PDF enthält keine Tischdefinition ($DEFINITION_FILE).")
        val xml = files[Spielprotokoll.FILE_NAME] ?: throw ResumeError("Das PDF enthält kein Spielprotokoll (${Spielprotokoll.FILE_NAME}).")
        val def = try { DefinitionLoader.load(defBytes) } catch (e: DefinitionError) { throw ResumeError("Tischdefinition im PDF ungültig: ${e.message}") }
        val hash = Canonical.definitionHashHex(defBytes)
        // A protocol written for another definition cannot even be parsed with this one: say so first.
        val claimed = Regex("""<spielprotokoll[^>]*\sdefinition="([0-9a-f]+)"""").find(String(xml, Charsets.UTF_8))?.groupValues?.get(1)
        if (claimed != hash) throw ResumeError("Die Tischdefinition im PDF passt nicht zum Spielprotokoll (Definition $claimed statt $hash).")
        val parsed = try { Spielprotokoll.parseXml(def, xml) } catch (e: Exception) { throw ResumeError("Spielprotokoll ungültig: ${e.message}") }
        val problems = Spielprotokoll.verify(def, parsed, hash)
        if (problems.isNotEmpty()) throw ResumeError(problems.joinToString("; "))

        val names = List(parsed.playerCount) { parsed.playerNames.getOrNull(it)?.ifBlank { null } ?: "Spieler ${it + 1}" }
        val engine = try { TableEngine(def, names, lang) } catch (e: Exception) { throw ResumeError("Tisch ungültig: ${e.message}") }
        for ((i, g) in parsed.games.withIndex()) {
            val r = engine.enter(GameInput(g.gameType, g.fields))
            if (r is EnterResult.Rejected) throw ResumeError("Spiel ${i + 1} ungültig: ${r.message}")
        }
        return ResumedTable(defBytes, def, names, engine)
    }
}
