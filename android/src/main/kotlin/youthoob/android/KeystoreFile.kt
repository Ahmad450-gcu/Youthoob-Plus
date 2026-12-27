package youthoob.android

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import youthoob.core.SecretStore
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps the sign-in in a [file] that only this app on this phone can read. The key never leaves Android's key store. */
class KeystoreFile(private val file: File) : SecretStore {

    override fun read(): String? = runCatching {
        val bytes = file.takeIf { it.exists() }?.readBytes() ?: return null
        val cipher = Cipher.getInstance(KIND)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, START))
        cipher.doFinal(bytes, START, bytes.size - START).decodeToString()
    }.getOrNull()

    override fun write(secret: String?) {
        if (secret == null) {
            file.delete()
            return
        }
        val cipher = Cipher.getInstance(KIND)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val draft = File(file.path + ".new")
        draft.writeBytes(cipher.iv + cipher.doFinal(secret.toByteArray()))
        check(draft.renameTo(file)) { "The sign-in could not be saved." }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(NAME, null) as? SecretKey)?.let { return it }
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val wanted = KeyGenParameterSpec.Builder(NAME, purposes).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(wanted) }.generateKey()
    }

    private companion object {
        const val KIND = "AES/GCM/NoPadding"
        const val NAME = "sign-in"

        /** The length of the random start that each encryption gets. */
        const val START = 12
    }
}
