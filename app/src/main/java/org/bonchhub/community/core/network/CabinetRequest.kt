package org.bonchhub.community.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CabinetRequest(@SerialName("user_id") val userId: String)
