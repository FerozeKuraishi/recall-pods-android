package app.recall.pods.policy

internal object SupportEmail {
    fun isValid(email: String): Boolean {
        val trimmed = email.trim()
        if (trimmed.isEmpty() || trimmed == "CONTACT_EMAIL_HERE") return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        val parts = trimmed.split('@')
        if (parts.size != 2) return false
        val (local, domain) = parts
        return local.isNotEmpty() && domain.length >= 3 && '.' in domain && !domain.startsWith('.') && !domain.endsWith('.')
    }
}
