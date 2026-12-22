package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.feature.cabinet.domain.CabinetPasswordState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CabinetPassword internal constructor(
    private val access: LkAccess,
    private val available: Boolean,
) {
    @Inject
    constructor(access: LkAccess) : this(access, available = !BuildConfig.USE_MOCK_DATA)

    val state: Flow<CabinetPasswordState> = access.state.map {
        CabinetPasswordState(
            isNeeded = available && (!it.hasCredentials || it.credentialsRejected),
            login = it.storedLogin.orEmpty(),
        )
    }

    suspend fun save(login: String, password: String) = access.verifyAndSave(login, password)
}
