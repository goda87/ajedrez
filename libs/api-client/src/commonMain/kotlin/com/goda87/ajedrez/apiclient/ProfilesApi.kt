package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.ClubMemberRequest
import com.goda87.ajedrez.api.FamilyMember
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.ProfileUpdate
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.http.encodeURLPathPart

/**
 * The family's online profiles, managed by its adult (plan 5.4): add a child, rename, change avatar, clubs, and
 * erasing a child or the whole family with everything the server holds about them. [token] is the adult's.
 */
@Inject
@SingleIn(AppScope::class)
public class ProfilesApi(private val client: ApiClient) {
    public suspend fun addChild(token: String, child: NewChild): FamilyMember =
        client.postAs(token, "v1/family/children", child)

    public suspend fun update(token: String, profileId: String, update: ProfileUpdate): ProfileCard =
        client.patchAs(token, "v1/profiles/${profileId.encodeURLPathPart()}", update)

    /** Erases the child and their sessions, games, challenges and reports on the server. */
    public suspend fun erase(token: String, profileId: String): Unit =
        client.deleteAs(token, "v1/profiles/${profileId.encodeURLPathPart()}")

    /** Erases the whole family's online account. */
    public suspend fun eraseFamily(token: String): Unit = client.deleteAs(token, "v1/family")

    public suspend fun joinClub(token: String, clubId: String, profileId: String): Unit =
        client.postAs(token, "v1/clubs/${clubId.encodeURLPathPart()}/members", ClubMemberRequest(profileId))

    public suspend fun leaveClub(token: String, clubId: String, profileId: String): Unit =
        client.deleteAs(token, "v1/clubs/${clubId.encodeURLPathPart()}/members/${profileId.encodeURLPathPart()}")
}
