package org.bonchhub.community.feature.dating.data

import org.bonchhub.community.feature.dating.domain.DatingBadgeSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class DatingBindings {
    @Binds
    abstract fun bindDatingBadgeSource(repository: DatingRepository): DatingBadgeSource
}
