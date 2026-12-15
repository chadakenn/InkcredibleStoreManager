package com.inkcredible.manager

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test

class SessionTest {
    @Test fun missingSessionRoutesTheNextStoreActionBackToLogin() {
        val api = StoreApi()
        api.logout()
        assertThrows(SessionExpired::class.java) { runBlocking { api.orders() } }
    }
}
