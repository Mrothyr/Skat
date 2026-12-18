package net.meekorah.skat.export

import net.meekorah.skat.model.Player
import net.meekorah.skat.model.Round
import java.time.Instant

/**
 * Machine-readable export of a table, embedded into the PDF as attachment
 * `spielliste.xml`. Format description: docs/spielliste-xml.md.
 * Pure Kotlin so it can be unit-tested on the JVM.
 */
object SpiellisteXml {

    const val NAMESPACE = "urn:meekorah:skat:spielliste:1"
    const val VERSION = 1
    const val FILE_NAME = "spielliste.xml"

    fun toXml(players: List<Player>, rounds: List<Round>, created: Instant): String {
        val n = players.size
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<spielliste xmlns=\"$NAMESPACE\" version=\"$VERSION\"")
        sb.append(" scoring=\"${if (n <= 3) "seeger" else "seeger-fabian"}\"")
        sb.append(" created=\"$created\" playerCount=\"$n\">\n")

        sb.append("  <players>\n")
        for ((i, p) in players.withIndex()) {
            val won = rounds.count { it.soloistIndex == i && it.won && !it.ueberreizt }
            val lost = rounds.count { it.soloistIndex == i && (!it.won || it.ueberreizt) }
            sb.append("    <player id=\"${i + 1}\" total=\"${p.total}\" won=\"$won\" lost=\"$lost\"/>\n")
        }
        sb.append("  </players>\n")

        sb.append("  <rounds>\n")
        for ((r, round) in rounds.withIndex()) {
            sb.append("    <round number=\"${round.number}\" soloist=\"${round.soloistIndex + 1}\"")
            sb.append(" game=\"${round.gameType.name}\"")
            round.suit?.let { sb.append(" suit=\"${it.name}\"") }
            if (!round.gameType.isNull) sb.append(" factor=\"${round.sppielen}\"")
            sb.append(" hand=\"${round.hand}\" schneider=\"${round.schneider}\"")
            sb.append(" schneiderAnnounced=\"${round.schneiderAngesagt}\"")
            sb.append(" schwarz=\"${round.schwarz}\" schwarzAnnounced=\"${round.schwarzAngesagt}\"")
            sb.append(" ouvert=\"${round.ouvert}\" bid=\"${round.reizwert}\"")
            sb.append(" won=\"${round.won}\" overbid=\"${round.ueberreizt}\" gameValue=\"${round.gameValue}\">\n")
            for ((i, p) in players.withIndex()) {
                sb.append("      <score player=\"${i + 1}\">${p.scores.getOrNull(r) ?: 0}</score>\n")
            }
            sb.append("    </round>\n")
        }
        sb.append("  </rounds>\n")
        sb.append("</spielliste>\n")
        return sb.toString()
    }
}
