package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ServerEvent

/**
 * Where the services send live events, after their transaction committed. Nothing is replayed: an app that
 * (re)connects gets [ServerEvent.Ready] and reloads the REST state, so an event lost while it was away costs
 * nothing. Ktor keeps a flow per profile; a Durable Object writes to the WebSockets tagged with the profile.
 */
public interface EventSink {
    public fun publish(profileId: String, event: ServerEvent)

    public fun publish(events: List<Pair<String, ServerEvent>>): Unit = events.forEach { (profile, event) ->
        publish(profile, event)
    }
}

/**
 * Who has the event stream open. A live game falls back to turn-based when one of its players has been away for a
 * while ([Games.DISCONNECT_GRACE]).
 */
public fun interface Presence {
    /** Since when (epoch ms) [profileId] has had no stream open, or `null` while one is. */
    public fun absentSince(profileId: String): Long?
}
