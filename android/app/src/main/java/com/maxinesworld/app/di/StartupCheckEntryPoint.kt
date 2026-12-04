package com.maxinesworld.app.di

import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.ParentAccountDao
import com.maxinesworld.coredatabase.VideoWatchLedgerDao
import com.maxinesworld.coredatabase.WallClockGuard
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentSession
import com.maxinesworld.featurerewards.BadgeAwarder
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface StartupCheckEntryPoint {
    fun database(): MaxinesDatabase
    fun parentAccountDao(): ParentAccountDao
    fun childProfileDao(): ChildProfileDao
    fun authManager(): ParentAuthManager
    fun parentSession(): ParentSession
    fun badgeAwarder(): BadgeAwarder
    fun videoWatchLedgerDao(): VideoWatchLedgerDao
    fun wallClockGuard(): WallClockGuard
}
