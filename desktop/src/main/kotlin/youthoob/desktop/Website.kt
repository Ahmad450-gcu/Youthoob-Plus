package youthoob.desktop

/** A sign-in on YouTube's website. It brings Home as it is there, comments, new playlists, and YouTube's own player. */
interface Website {
    val signedIn: Boolean
    /** [onEnd] hears whether the user signed in, on any thread. The window then shows [next], where Google may ask for the [code]. */
    fun signIn(next: String? = null, code: String? = null, onEnd: (Boolean) -> Unit)
    fun closeWindow() {}
    fun signOut()
}
