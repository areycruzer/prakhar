package org.prakhar.field

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Authenticated bounded chunks allow large media to stay encrypted without buffering the full take. */
internal object ReviewEncryption {
    private const val ALIAS = "prakhar.motion.private.v1"
    private const val MAGIC = 0x50524b31
    private const val MAX = 512L * 1024 * 1024
    private const val CHUNK = 128 * 1024

    @Synchronized private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }
    private fun bind(cipher: Cipher, scope: String, sequence: Int) {
        cipher.updateAAD(scope.toByteArray(Charsets.UTF_8))
        cipher.updateAAD(ByteBuffer.allocate(4).putInt(sequence).array())
    }

    fun write(input: InputStream, file: File, scope: String) {
        val secret=key()
        file.outputStream().use { disk ->
            val output=DataOutputStream(disk)
            output.writeInt(MAGIC)
            val buffer=ByteArray(CHUNK)
            var sequence=0
            var total=0L
            while (true) {
                var n=0
                while(n<CHUNK) {
                    val read=input.read(buffer,n,CHUNK-n)
                    if(read<=0) break
                    n+=read
                }
                total+=n
                require(total<=MAX) { "Local evidence exceeds 512 MiB" }
                val cipher=Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE,secret)
                bind(cipher,scope,sequence++)
                val encrypted=cipher.doFinal(buffer,0,n)
                output.writeInt(encrypted.size)
                output.write(cipher.iv)
                output.write(encrypted)
                if(n==0) break
            }
            output.flush()
            disk.fd.sync()
        }
    }

    fun read(file: File, output: OutputStream, scope: String) {
        val secret=key()
        DataInputStream(file.inputStream().buffered()).use { input ->
            require(input.readInt()==MAGIC)
            var sequence=0
            var total=0L
            while (true) {
                val len=input.readInt()
                require(len in 16..CHUNK+16)
                val iv=ByteArray(12).also(input::readFully)
                val encrypted=ByteArray(len).also(input::readFully)
                val cipher=Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE,secret,GCMParameterSpec(128,iv))
                bind(cipher,scope,sequence++)
                val plain=cipher.doFinal(encrypted)
                if (plain.isEmpty()) {
                    require(input.read()==-1)
                    return
                }
                total+=plain.size
                require(total<=MAX)
                output.write(plain)
            }
        }
    }
}
