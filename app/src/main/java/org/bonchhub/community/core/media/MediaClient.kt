package org.bonchhub.community.core.media

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MediaClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PrivateImageLoader

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MessengerImageLoader
