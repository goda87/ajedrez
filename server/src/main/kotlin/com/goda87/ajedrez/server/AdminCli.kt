package com.goda87.ajedrez.server

import com.goda87.ajedrez.server.db.ServerDatabase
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
        val options = args.drop(1).chunked(2).associate { it.first() to it.getOrNull(1) }
        val club = clubId?.let { database.clubQueries.clubName(it).executeAsOneOrNull() }
        return when {
            clubId == null || options.keys.any { it !in setOf("--uses", "--days") } -> {
                usage()
            }

            club == null -> {
                notFound("club", clubId)
            }

            else -> {
                val uses = options["--uses"]?.toIntOrNull() ?: Invites.DEFAULT_USES
                val days = options["--days"]?.toIntOrNull() ?: Invites.DEFAULT_DAYS
                val invite = invites.create(clubId, createdBy = null, maxUses = uses, validForDays = days)
                out("Invitation to \"$club\": ${invite.code}")
                out("  $uses uses, until ${Instant.fromEpochMilliseconds(invite.expiresAt)} (id ${invite.id})")
                out("  The code is shown only now: only its hash is stored.")
                0
            }
        }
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
            """.trimMargin(),
        )
        return 2
    }
}
