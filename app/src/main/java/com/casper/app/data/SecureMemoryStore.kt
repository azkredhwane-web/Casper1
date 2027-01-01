package com.casper.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores learned facts in app-private storage encrypted with an AES-GCM key
 * held by Android Keystore. The key is non-exportable and never written to disk.
 */
class SecureMemoryStore(context: Context) {
    private val directory = File(context.filesDir, "casper_secure").apply {
        check(exists() || mkdirs()) { "Cannot create secure memory directory" }
    }
    private val file = File(directory, "learned-memory.enc")
    private val temporary = File(directory, "learned-memory.tmp")
    private val keyAlias = "casper_learned_memory_v1"

    @Synchronized
    fun load(): List<String> {
        if (!file.exists()) return emptyList()
        val bytes = file.readBytes()
        require(bytes.size > 12) { "Secure memory file is invalid" }
        val iv = bytes.copyOfRange(0, 12)
        val encrypted = bytes.copyOfRange(12, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val json = String(cipher.doFinal(encrypted), Charsets.UTF_8)
        val array = JSONArray(json)
        return (0 until array.length()).map { array.getString(it) }.distinct()
    }

    @Synchronized
    fun save(facts: List<String>) {
        val array = JSONArray()
        facts.distinct().takeLast(100).forEach { fact -> array.put(fact) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(array.toString().toByteArray(Charsets.UTF_8))
        val output = cipher.iv + encrypted

        // Flush the complete encrypted payload before replacing the previous file.
        FileOutputStream(temporary).use { stream ->
            stream.write(output)
            stream.fd.sync()
        }
        try {
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    @Synchronized
    fun clear() {
        if (temporary.exists() && !temporary.delete()) {
            error("Cannot remove temporary secure memory file")
        }
        if (file.exists() && !file.delete()) error("Cannot delete secure memory file")
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
