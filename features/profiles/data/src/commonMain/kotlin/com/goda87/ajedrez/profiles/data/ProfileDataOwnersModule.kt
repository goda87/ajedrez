package com.goda87.ajedrez.profiles.data

import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Multibinds

/** A build with no feature storing per-profile data is still valid. */
@ContributesTo(AppScope::class)
public interface ProfileDataOwnersModule {
    @Multibinds(allowEmpty = true)
    public val profileDataOwners: Set<ProfileDataOwner>
}
