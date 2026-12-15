package com.folio.feature.discovery.notifications

import com.folio.core.database.FolioPreferencesRepository
import com.folio.core.network.WeiboNetworkClient
import com.folio.feature.auth.AccountRepository

object UnreadRuntimeBridge {
    @Volatile
    var accountRepository: AccountRepository? = null
        private set

    @Volatile
    var networkClient: WeiboNetworkClient? = null
        private set

    @Volatile
    var preferencesRepository: FolioPreferencesRepository? = null
        private set

    @Volatile
    var launcherActivityClass: Class<*>? = null
        private set

    @Volatile
    var openTabExtraKey: String = "extra_open_tab"
        private set

    fun initialize(
        accountRepository: AccountRepository,
        networkClient: WeiboNetworkClient,
        preferencesRepository: FolioPreferencesRepository,
        launcherActivityClass: Class<*>,
        openTabExtraKey: String,
    ) {
        this.accountRepository = accountRepository
        this.networkClient = networkClient
        this.preferencesRepository = preferencesRepository
        this.launcherActivityClass = launcherActivityClass
        this.openTabExtraKey = openTabExtraKey
    }
}
