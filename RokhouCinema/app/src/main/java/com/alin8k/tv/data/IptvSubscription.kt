package com.alin8k.tv.data

import java.net.URI
import java.util.Locale

enum class IptvProtocol {
    XTREAM, STALKER, M3U, M3U8
}

/**
 * Input model only. Do not log credentials or persist this object as plaintext.
 * Secure persistence will be added with the subscription-management milestone.
 */
data class IptvSubscription(
    val name: String,
    val protocol: IptvProtocol,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val macAddress: String = "",
    val playlistUrl: String = ""
) {
    fun validate(): ValidationResult {
        if (name.isBlank()) return ValidationResult.Invalid("Le nom est obligatoire.")

        return when (protocol) {
            IptvProtocol.XTREAM -> {
                val server = validateHttpUrl(serverUrl)
                when {
                    server != null -> ValidationResult.Invalid("Adresse du serveur invalide.")
                    username.isBlank() -> ValidationResult.Invalid("Le nom d’utilisateur est obligatoire.")
                    password.isBlank() -> ValidationResult.Invalid("Le mot de passe est obligatoire.")
                    else -> ValidationResult.Valid
                }
            }
            IptvProtocol.STALKER -> {
                val server = validateHttpUrl(serverUrl)
                when {
                    server != null -> ValidationResult.Invalid("Adresse du portail invalide.")
                    !MAC_REGEX.matches(macAddress.trim().uppercase(Locale.ROOT)) ->
                        ValidationResult.Invalid("Adresse MAC invalide.")
                    else -> ValidationResult.Valid
                }
            }
            IptvProtocol.M3U, IptvProtocol.M3U8 -> {
                if (validateHttpUrl(playlistUrl) != null) {
                    ValidationResult.Invalid("Lien de playlist invalide.")
                } else {
                    ValidationResult.Valid
                }
            }
        }
    }

    companion object {
        private val MAC_REGEX = Regex("^(?:[0-9A-F]{2}:){5}[0-9A-F]{2}$")

        private fun validateHttpUrl(value: String): String? {
            return try {
                val uri = URI(value.trim())
                if ((uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                    !uri.host.isNullOrBlank() && uri.userInfo == null
                ) null else "invalid"
            } catch (_: Exception) {
                "invalid"
            }
        }
    }
}

sealed class ValidationResult {
    data object Valid : ValidationResult()
    data class Invalid(val message: String) : ValidationResult()
}
