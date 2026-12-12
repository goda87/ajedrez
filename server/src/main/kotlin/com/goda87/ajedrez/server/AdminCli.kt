package com.goda87.ajedrez.server

import com.goda87.ajedrez.server.db.ServerDatabase
import java.text.Normalizer
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The administrator's tools, run against the same database as the server (plan 5.2: no web panel in the MVP):
 *
 * ```
 * ./gradlew :server:run --args="club create 4ºB"
 * docker exec ajedrez /app/bin/server invite create <clubId> --uses 30 --days 14
 * ```
 *
 * Returns the process exit code; everything it prints goes through [out].
 */
class AdminCli(private val database: ServerDatabase, clock: Clock, private val out: (String) -> Unit) {
    private val invites = Invites(database, clock, DeviceTokens(database, clock))
    private val clock = clock

    fun run(args: List<String>): Int = try {
        when (args.take(2)) {
            listOf("club", "create") -> createClub(args.drop(2).joinToString(" ").trim())
            listOf("club", "list") -> listClubs()
            listOf("invite", "create") -> createInvite(args.drop(2))
            listOf("invite", "list") -> listInvites(args.getOrNull(2))
            listOf("invite", "revoke") -> revokeInvite(args.getOrNull(2))
            listOf("report", "list") -> listReports()
            listOf("report", "resolve") -> resolveReport(args.getOrNull(2))
            listOf("profile", "find") -> findProfiles(args.drop(2).joinToString(" ").trim())
            listOf("family", "erase") -> eraseFamily(args.getOrNull(2))
            listOf("family", "list-childless") -> listChildless()
            else -> usage()
        }
    } catch (problem: ApiProblem) {
        out("Error: ${problem.code}")
        1
    }

    private fun createClub(name: String): Int {
        if (name.isEmpty()) return usage()
        val id = UUID.randomUUID().toString()
        database.clubQueries.insertClub(id, name, null, clock.now().toEpochMilliseconds())
        out("Club \"$name\": $id")
        return 0
    }

    private fun listClubs(): Int {
        database.clubQueries.allClubs().executeAsList().forEach { out("${it.id}  ${it.name}  (${it.members} members)") }
        return 0
    }

    private fun createInvite(args: List<String>): Int {
        val clubId = args.firstOrNull()
        val options = parseOptions(args.drop(1))
        val club = clubId?.let { database.clubQueries.clubName(it).executeAsOneOrNull() }
        return when {
            clubId == null || options == null -> {
                usage()
            }

            club == null -> {
                notFound("club", clubId)
            }

            else -> {
                val uses = options["--uses"] ?: Invites.DEFAULT_USES
                val days = options["--days"] ?: Invites.DEFAULT_DAYS
                val invite = invites.create(clubId, createdBy = null, maxUses = uses, validForDays = days)
                out("Invitation to \"$club\": ${invite.code}")
                out("  $uses uses, until ${Instant.fromEpochMilliseconds(invite.expiresAt)} (id ${invite.id})")
                out("  The code is shown only now: only its hash is stored.")
                0
            }
        }
    }

    /**
     * `--uses N --days N`, or `null` when anything is off: a typo must not quietly mint a 30-use, 14-day
     * invitation.
     */
    private fun parseOptions(tokens: List<String>): Map<String, Int>? {
        if (tokens.size % 2 != 0) return null
        val pairs = tokens.chunked(2).map { (name, value) -> name to value.toIntOrNull() }
        val valid = pairs.all { (name, value) -> name in INVITE_OPTIONS && value != null } &&
            pairs.map { it.first }.toSet().size == pairs.size
        return if (valid) pairs.associate { (name, value) -> name to (value ?: 0) } else null
    }

    private fun listInvites(clubId: String?): Int {
        clubId ?: return usage()
        database.clubQueries.clubName(clubId).executeAsOneOrNull() ?: return notFound("club", clubId)
        val now = clock.now().toEpochMilliseconds()
        invites.list(clubId).forEach {
            val state = when {
                it.revoked -> "revoked"
                it.expiresAt <= now -> "expired"
                it.uses >= it.maxUses -> "used up"
                else -> "active"
            }
            out("${it.id}  ${it.uses}/${it.maxUses} uses  until ${Instant.fromEpochMilliseconds(it.expiresAt)}  $state")
        }
        return 0
    }

    private fun revokeInvite(inviteId: String?): Int {
        inviteId ?: return usage()
        invites.clubOf(inviteId) ?: return notFound("invitation", inviteId)
        invites.revoke(inviteId)
        out("Revoked $inviteId")
        return 0
    }

    /** Open reports, oldest first. Acting on one (renaming, erasing, removing from a club) is the admin's call. */
    private fun listReports(): Int {
        val reports = database.reportQueries.openReports().executeAsList()
        if (reports.isEmpty()) out("No open reports")
        reports.forEach {
            val game = it.game_id?.let { id -> "  game $id" }.orEmpty()
            out(
                "${it.id}  ${Instant.fromEpochMilliseconds(it.created_at)}  ${it.reason}  " +
                    "\"${it.reporter.ifEmpty { "(adult)" }}\" about \"${it.reported}\" (${it.reported_id})$game",
            )
        }
        return 0
    }

    private fun resolveReport(reportId: String?): Int {
        reportId ?: return usage()
        val resolved = database.reportQueries.resolveReport(now = clock.now().toEpochMilliseconds(), id = reportId)
        if (resolved.value != 1L) return notFound("open report", reportId)
        out("Resolved $reportId")
        return 0
    }

    /** Finds who a request by email is about: children by nickname (case and accents ignored), family and clubs. */
    private fun findProfiles(text: String): Int {
        if (text.isEmpty()) return usage()
        val wanted = searchable(text)
        val found = database.profileQueries.childrenWithClubs().executeAsList()
            .filter { searchable(it.nickname).contains(wanted) }
            .take(MAX_FOUND)
        if (found.isEmpty()) out("No child with \"$text\" (a family without children: family list-childless)")
        found.forEach { out("${it.id}  ${it.nickname}  family ${it.account_id}  clubs: ${it.clubs ?: "-"}") }
        return 0
    }

    private fun listChildless(): Int {
        val accounts = database.profileQueries.childlessAccounts().executeAsList()
        if (accounts.isEmpty()) out("No family without children")
        accounts.forEach { out("${it.id}  since ${Instant.fromEpochMilliseconds(it.created_at)}") }
        return 0
    }

    /**
     * The right to erasure on request (docs/SAFETY_PRIVACY.md): erases the whole family of [id] — a profile's or
     * the family's own id — with every profile, session, game, challenge and report, as `DELETE /v1/family` does.
     */
    private fun eraseFamily(id: String?): Int {
        id ?: return usage()
        val erased = database.writeTransaction {
            val account = database.profileQueries.activeProfile(id).executeAsOneOrNull()?.account_id
                ?: id.takeIf { database.profileQueries.accountExists(it).executeAsOne() > 0 }
            account?.let {
                val nicknames = database.profileQueries.childNicknamesOfAccount(it).executeAsList()
                database.profileQueries.eraseAccount(it)
                it to nicknames
            }
        } ?: return notFound("profile or family", id)
        val (account, nicknames) = erased
        out("Erased the family $account (children: ${nicknames.ifEmpty { listOf("none") }.joinToString()})")
        return 0
    }

    private fun searchable(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

    private fun notFound(what: String, id: String): Int {
        out("No $what $id")
        return 1
    }

    private fun usage(): Int {
        out(
            """
            |Usage:
            |  club create <name>
            |  club list
            |  invite create <clubId> [--uses N (1-${Invites.MAX_USES}, ${Invites.DEFAULT_USES})] [--days N (1-${Invites.MAX_DAYS}, ${Invites.DEFAULT_DAYS})]
            |  invite list <clubId>
            |  invite revoke <inviteId>
            |  report list
            |  report resolve <reportId>
            |  profile find <nickname>
            |  family erase <profileId|accountId>
            |  family list-childless
            """.trimMargin(),
        )
        return 2
    }

    private companion object {
        val INVITE_OPTIONS = setOf("--uses", "--days")
        const val MAX_FOUND = 50
    }
}
