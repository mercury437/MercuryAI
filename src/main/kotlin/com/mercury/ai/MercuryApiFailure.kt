package com.mercury.ai

import java.io.IOException
import java.net.http.HttpTimeoutException

internal enum class FailureKind {
    AUTHENTICATION, PERMISSIONS, MODEL, ENDPOINT, QUOTA, RATE_LIMIT, NETWORK, TIMEOUT, SERVICE, INVALID_REQUEST, STREAM
}

class ApiFailure internal constructor(
    internal val kind: FailureKind,
    val detail: String,
    val status: Int? = null
) {
    internal fun describe(russian: Boolean): String {
        fun tr(ru: String, en: String) = if (russian) ru else en
        val advice = when (kind) {
            FailureKind.AUTHENTICATION -> tr("Проверьте API-ключ в настройках профиля.", "Check the API key in the profile settings.")
            FailureKind.PERMISSIONS -> tr("Проверьте права ключа и доступ профиля к модели.", "Check the key permissions and the profile's model access.")
            FailureKind.MODEL -> tr("Модель недоступна. Проверьте её ID и доступ у провайдера.", "Model unavailable. Check its ID and your access with the provider.")
            FailureKind.ENDPOINT -> tr("Проверьте Base URL и тип API в профиле.", "Check the profile's Base URL and API type.")
            FailureKind.QUOTA -> tr("Проверьте баланс, квоту и лимит расходов у провайдера.", "Check your provider balance, quota, and spending limits.")
            FailureKind.RATE_LIMIT -> tr("Слишком много запросов. Подождите и повторите.", "Too many requests. Wait and retry.")
            FailureKind.NETWORK -> tr("Соединение прервалось. Проверьте сеть и доступность адреса API.", "The connection failed. Check your network and API address.")
            FailureKind.TIMEOUT -> tr("Провайдер долго не отвечал. Повторите запрос или уменьшите контекст.", "The provider timed out. Retry or use less context.")
            FailureKind.SERVICE -> tr("У провайдера временный сбой. Повторите позже.", "The provider is having a service issue. Retry later.")
            FailureKind.INVALID_REQUEST -> tr("Проверьте модель, параметры генерации и размер контекста.", "Check the model, generation options, and context size.")
            FailureKind.STREAM -> tr("Ответ прервался. Если часть текста сохранилась, нажмите «Продолжить ответ».", "The response was interrupted. If some text was saved, use Continue reply.")
        }
        val technical = listOfNotNull(status?.let { "HTTP $it" }, detail.takeIf(String::isNotBlank)).joinToString(" · ")
        return listOf(advice, technical).filter(String::isNotBlank).joinToString("\n")
    }
}

internal fun classifyApiFailure(status: Int?, message: String, cause: Throwable? = null): FailureKind {
    val detail = message.lowercase()
    return when {
        status == 401 || "authentication_error" in detail || "invalid_api_key" in detail || "invalid x-api-key" in detail ->
            FailureKind.AUTHENTICATION
        status == 402 || "insufficient_quota" in detail || "credit balance" in detail || "billing_hard_limit" in detail ->
            FailureKind.QUOTA
        "model_not_found" in detail || ("model" in detail &&
            listOf("does not exist", "not found", "not available", "not have access", "unsupported model").any(detail::contains)) ->
            FailureKind.MODEL
        status == 403 || "permission_error" in detail -> FailureKind.PERMISSIONS
        status == 429 || "rate_limit" in detail -> FailureKind.RATE_LIMIT
        status == 408 || status == 504 || cause is HttpTimeoutException -> FailureKind.TIMEOUT
        status == 404 -> FailureKind.ENDPOINT
        (status != null && status in 500..599) || "overloaded_error" in detail -> FailureKind.SERVICE
        status == 400 || status == 413 || status == 422 -> FailureKind.INVALID_REQUEST
        cause is IOException -> FailureKind.NETWORK
        else -> FailureKind.STREAM
    }
}
