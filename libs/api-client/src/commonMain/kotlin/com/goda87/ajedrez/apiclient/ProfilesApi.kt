package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.AddChildRequest
import com.goda87.ajedrez.api.ClubMemberRequest
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.ProfileUpdate
import com.goda87.ajedrez.api.SessionGrant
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
    /** The answer is the new child's session on this device. */
    public suspend fun addChild(token: String, nickname: String, avatarId: String): SessionGrant =
        client.postAs(token, "v1/family/children", AddChildRequest(nickname, avatarId, devicePlatform))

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
