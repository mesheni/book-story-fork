/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ua.acclorite.book_story.data.service.CoverImageHandlerImpl
import ua.acclorite.book_story.data.service.FileProviderImpl
import ua.acclorite.book_story.data.speech.AndroidSpeechAudioFocus
import ua.acclorite.book_story.data.speech.AndroidSpeechEngine
import ua.acclorite.book_story.data.speech.AndroidSpeechPlaybackHost
import ua.acclorite.book_story.domain.service.AndroidReadingClock
import ua.acclorite.book_story.domain.service.CoverImageHandler
import ua.acclorite.book_story.domain.service.FileProvider
import ua.acclorite.book_story.domain.service.ReadingClock
import ua.acclorite.book_story.domain.service.SpeechAudioFocus
import ua.acclorite.book_story.domain.service.SpeechEngine
import ua.acclorite.book_story.domain.service.SpeechPlaybackHost
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ServiceModule {

    @Binds
    @Singleton
    abstract fun bindFileProvider(
        fileProviderImpl: FileProviderImpl
    ): FileProvider

    @Binds
    @Singleton
    abstract fun bindCoverImageHandler(
        coverImageHandlerImpl: CoverImageHandlerImpl
    ): CoverImageHandler

    @Binds
    @Singleton
    abstract fun bindReadingClock(
        androidReadingClock: AndroidReadingClock
    ): ReadingClock

    @Binds
    @Singleton
    abstract fun bindSpeechEngine(
        engine: AndroidSpeechEngine
    ): SpeechEngine

    @Binds
    @Singleton
    abstract fun bindSpeechPlaybackHost(
        host: AndroidSpeechPlaybackHost
    ): SpeechPlaybackHost

    @Binds
    @Singleton
    abstract fun bindSpeechAudioFocus(
        audioFocus: AndroidSpeechAudioFocus
    ): SpeechAudioFocus
}