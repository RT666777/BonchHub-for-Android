package org.bonchhub.community.feature.username.domain

fun usernameNeedsPublicProfile(isProfilePublic: Boolean?): Boolean = isProfilePublic == false
