package lt.ehu.unwalked.core.session

data class AccessToken(val value: String, val expiresAtMillis: Long, val email: String) {
    fun isExpired(nowMillis: Long): Boolean = nowMillis >= expiresAtMillis
}

interface TokenStore {
    fun read(): AccessToken?
    fun write(token: AccessToken)
    fun clear()
}
