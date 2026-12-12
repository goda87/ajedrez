package com.goda87.ajedrez.api

import kotlinx.serialization.Serializable

/** Every error body: a stable code for the app, never a message or a stack trace. */
@Serializable
public data class ApiError(val error: String)

public object ErrorCodes {
    public const val BAD_REQUEST: String = "bad_request"
    public const val UNAUTHORIZED: String = "unauthorized"
    public const val FORBIDDEN: String = "forbidden"
    public const val NOT_FOUND: String = "not_found"
    public const val TOO_MANY_REQUESTS: String = "too_many_requests"
    public const val INTERNAL: String = "internal"

    /** An invitation that does not exist, expired, was revoked or ran out of uses: the app cannot tell which. */
    public const val INVITE_INVALID: String = "invite_invalid"

    /** A link code that does not exist, expired or was already used. */
    public const val LINK_CODE_INVALID: String = "link_code_invalid"
    public const val TERMS_NOT_ACCEPTED: String = "terms_not_accepted"
    public const val NO_CHILDREN: String = "no_children"
    public const val TOO_MANY_CHILDREN: String = "too_many_children"
    public const val UNKNOWN_PROFILE: String = "unknown_profile"
    public const val NICKNAME_LENGTH: String = "nickname_length"
    public const val NICKNAME_CHARACTERS: String = "nickname_characters"
    public const val NICKNAME_DIGITS: String = "nickname_digits"
    public const val NICKNAME_BLOCKED: String = "nickname_blocked"
    public const val NICKNAME_TAKEN: String = "nickname_taken"
    public const val AVATAR_INVALID: String = "avatar_invalid"
    public const val CHALLENGE_EXISTS: String = "challenge_exists"
    public const val TOO_MANY_CHALLENGES: String = "too_many_challenges"
    public const val ILLEGAL_MOVE: String = "illegal_move"
    public const val NOT_YOUR_TURN: String = "not_your_turn"

    /** The ply sent is not the next one, or a different move was already played at it. */
    public const val PLY_CONFLICT: String = "ply_conflict"
    public const val GAME_OVER: String = "game_over"
    public const val NO_DRAW_OFFER: String = "no_draw_offer"
    public const val UNKNOWN_REACTION: String = "unknown_reaction"
    public const val UNKNOWN_REASON: String = "unknown_reason"
}
