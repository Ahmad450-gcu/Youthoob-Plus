package youthoob.windows

import com.sun.jna.platform.win32.Crypt32Util
import youthoob.core.SecretStore
import java.io.File

/** A secret that Windows encrypts, so that only this Windows user can read it. */
class ProtectedFile(private val file: File) : SecretStore {
    override fun read(): String? =
        runCatching { Crypt32Util.cryptUnprotectData(file.readBytes()).decodeToString() }.getOrNull()

    override fun write(secret: String?) {
        if (secret == null) {
            file.delete()
        } else {
            file.parentFile.mkdirs()
            file.writeBytes(Crypt32Util.cryptProtectData(secret.encodeToByteArray()))
        }
    }
}
