package lt.ehu.unwalked.core.session

class InMemoryTokenStore(private var token: AccessToken? = null) : TokenStore {
    override fun read(): AccessToken? = token
    override fun write(token: AccessToken) {
        this.token = token
    }
    override fun clear() {
        token = null
    }
}
