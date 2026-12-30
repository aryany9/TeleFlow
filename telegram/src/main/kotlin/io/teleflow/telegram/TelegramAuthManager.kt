package io.teleflow.telegram

import io.teleflow.core.common.Clock
import io.teleflow.core.common.RedactionUtils
import io.teleflow.core.database.TeleFlowLocalRepository
import io.teleflow.core.models.TelegramAccount
import io.teleflow.core.models.TelegramAuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.TdApi

/**
 * Handles TDLib personal-account authorization state machine (phone, code, 2FA password, logout).
 * Never stores OTP codes or 2FA passwords anywhere on disk or in logs.
 */
class TelegramAuthManager(
    private val tdLibManager: TdLibManager,
    private val localRepository: TeleFlowLocalRepository,
    private val clock: Clock
) {
    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Uninitialized)
    val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    @Volatile
    private var lastSubmittedPhoneMasked: String = ""

    fun markMissingCredentials() {
        _authState.value = TelegramAuthState.MissingApiCredentials
    }

    fun markError(message: String, recoverable: Boolean = true) {
        _authState.value = TelegramAuthState.Error(RedactionUtils.redactForLog(message), recoverable)
    }

    suspend fun handleAuthorizationState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                _authState.value = TelegramAuthState.WaitingTdlibParameters
                runCatching {
                    tdLibManager.sendTdlibParameters()
                }.onFailure { err ->
                    _authState.value = TelegramAuthState.Error(
                        message = "Failed to initialize local TDLib database: ${RedactionUtils.redactForLog(err.message ?: "unknown error")}",
                        recoverable = true
                    )
                }
            }

            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _authState.value = TelegramAuthState.WaitingPhoneNumber
            }

            is TdApi.AuthorizationStateWaitCode -> {
                val codeLength = when (val type = state.codeInfo?.type) {
                    is TdApi.AuthenticationCodeTypeTelegramMessage -> type.length
                    is TdApi.AuthenticationCodeTypeSms -> type.length
                    is TdApi.AuthenticationCodeTypeCall -> type.length
                    else -> null
                }
                _authState.value = TelegramAuthState.WaitingCode(
                    phoneNumberMasked = lastSubmittedPhoneMasked.ifBlank { "***" },
                    codeLength = codeLength
                )
            }

            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = TelegramAuthState.WaitingPassword(
                    passwordHint = state.passwordHint.orEmpty(),
                    hasRecoveryEmail = state.hasRecoveryEmailAddress
                )
            }

            is TdApi.AuthorizationStateReady -> {
                val account = fetchAndPersistCurrentUser()
                if (account != null) {
                    _authState.value = TelegramAuthState.Ready(account)
                } else {
                    _authState.value = TelegramAuthState.Error(
                        "Authenticated, but could not load account profile.",
                        recoverable = true
                    )
                }
            }

            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = TelegramAuthState.LoggingOut
            }

            is TdApi.AuthorizationStateClosing -> {
                // Transient closing state.
            }

            is TdApi.AuthorizationStateClosed -> {
                localRepository.clearAccounts()
                localRepository.clearChannels()
                _authState.value = TelegramAuthState.Closed
            }

            else -> {
                // Ignore unsupported authorization states (e.g., QR/email registration flows).
            }
        }
    }

    suspend fun submitPhoneNumber(phoneNumber: String): Result<Unit> = runCatching {
        val normalized = phoneNumber.trim()
        require(normalized.startsWith("+") && normalized.count { it.isDigit() } >= 7) {
            "Enter your phone number in international format (e.g., +919876543210)."
        }
        lastSubmittedPhoneMasked = RedactionUtils.maskPhoneNumber(normalized)
        tdLibManager.send(TdApi.SetAuthenticationPhoneNumber(normalized, null))
        Unit
    }

    suspend fun submitAuthCode(code: String): Result<Unit> = runCatching {
        val cleaned = code.trim()
        require(cleaned.isNotEmpty() && cleaned.all { it.isDigit() }) {
            "Enter the numeric Telegram verification code."
        }
        tdLibManager.send(TdApi.CheckAuthenticationCode(cleaned))
        Unit
    }

    suspend fun submitPassword(password: String): Result<Unit> = runCatching {
        require(password.isNotEmpty()) { "Enter your two-step verification password." }
        tdLibManager.send(TdApi.CheckAuthenticationPassword(password))
        Unit
    }

    suspend fun resendAuthCode(): Result<Unit> = runCatching {
        tdLibManager.send(TdApi.ResendAuthenticationCode(null))
        Unit
    }

    suspend fun logout(): Result<Unit> = runCatching {
        _authState.value = TelegramAuthState.LoggingOut
        tdLibManager.send(TdApi.LogOut())
        localRepository.clearAccounts()
        localRepository.clearChannels()
        Unit
    }

    private suspend fun fetchAndPersistCurrentUser(): TelegramAccount? = runCatching {
        val user = tdLibManager.send(TdApi.GetMe())
        val masked = if (user.phoneNumber.isNotBlank()) {
            RedactionUtils.maskPhoneNumber(user.phoneNumber)
        } else {
            lastSubmittedPhoneMasked.ifBlank { "***" }
        }
        val account = TelegramAccount(
            userId = user.id,
            phoneNumberMasked = masked,
            firstName = user.firstName.orEmpty(),
            lastName = user.lastName.orEmpty(),
            username = TelegramMessageMapper.extractPrimaryUsername(user.usernames),
            isActive = true,
            lastAuthenticatedAtMs = clock.nowMs()
        )
        localRepository.saveActiveAccount(account)
        account
    }.getOrNull()
}
