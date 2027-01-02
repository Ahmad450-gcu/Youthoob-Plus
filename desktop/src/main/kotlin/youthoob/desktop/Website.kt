package youthoob.desktop

/** A sign-in on YouTube's website, for YouTube's own player. */
interface Website {
    val signedIn: Boolean
    /** [onEnd] hears whether the user signed in, on any thread. */
    fun signIn(onEnd: (Boolean) -> Unit)
    fun signOut()
}
