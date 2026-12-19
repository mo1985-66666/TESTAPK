package com.myrouter.app

import com.myrouter.app.data.router.LoginResultCode
import com.myrouter.app.data.router.LoginResultMapper
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginResultMapperTest {

    @Test
    fun fromCode_mapsAllDocumentedFiberhomeCodes() {
        assertEquals(LoginResultCode.SUCCESS, LoginResultMapper.fromCode(0))
        assertEquals(LoginResultCode.ALREADY_LOGGED_IN, LoginResultMapper.fromCode(1))
        assertEquals(LoginResultCode.TOO_MANY_ATTEMPTS, LoginResultMapper.fromCode(2))
        assertEquals(LoginResultCode.ACCOUNT_DISABLED, LoginResultMapper.fromCode(3))
        assertEquals(LoginResultCode.WRONG_CREDENTIALS, LoginResultMapper.fromCode(4))
        assertEquals(LoginResultCode.ACCOUNT_UNAVAILABLE, LoginResultMapper.fromCode(9))
        assertEquals(LoginResultCode.LOGIN_FAILED, LoginResultMapper.fromCode(100))
        assertEquals(LoginResultCode.LOGIN_FAILED, LoginResultMapper.fromCode(999))
    }

    @Test
    fun fromHintText_mapsCommonRouterErrorMessages() {
        assertEquals(
            LoginResultCode.ALREADY_LOGGED_IN,
            LoginResultMapper.fromHintText("Another user has already logged in.")
        )
        assertEquals(
            LoginResultCode.TOO_MANY_ATTEMPTS,
            LoginResultMapper.fromHintText("Too many failed attempts, locked for 5 minutes")
        )
        assertEquals(
            LoginResultCode.ACCOUNT_DISABLED,
            LoginResultMapper.fromHintText("This account is disabled")
        )
        assertEquals(
            LoginResultCode.WRONG_CREDENTIALS,
            LoginResultMapper.fromHintText("Invalid username or password")
        )
        assertEquals(
            LoginResultCode.ACCOUNT_UNAVAILABLE,
            LoginResultMapper.fromHintText("User account unavailable")
        )
        assertEquals(
            LoginResultCode.LOGIN_FAILED,
            LoginResultMapper.fromHintText("Unknown error occurred")
        )
    }

    @Test
    fun extractLoginResultCode_readsJsonAndStringValues() {
        assertEquals(0, LoginResultMapper.extractLoginResultCode("""{"login_result":0}"""))
        assertEquals(4, LoginResultMapper.extractLoginResultCode("""{"data":{"login_result":"4"}}"""))
        assertEquals(null, LoginResultMapper.extractLoginResultCode("""{"status":"unknown"}"""))
    }
}
