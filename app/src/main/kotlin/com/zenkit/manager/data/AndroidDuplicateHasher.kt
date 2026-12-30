package com.zenkit.manager.data

import com.zenkit.manager.domain.model.DuplicateHasher
import com.zenkit.manager.domain.model.FileRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/**
 * 以流式 SHA-256 计算文件内容指纹：跳过符号链接、普通文件以外的路径与读取失败的文件，
 * 读取在 IO 线程进行，避免大文件阻塞主线程。
 */
class AndroidDuplicateHasher : DuplicateHasher {
    override suspend fun hashes(files: List<FileRecord>): Map<String, String> = withContext(Dispatchers.IO) {
        val result = LinkedHashMap<String, String>(files.size)
        for (file in files) {
            val digest = digestOf(file.path) ?: continue
            result[file.path] = digest
        }
        result
    }

    private fun digestOf(path: String): String? = try {
        val file = File(path)
        if (!file.isFile || Files.isSymbolicLink(file.toPath())) {
            null
        } else {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            toHex(digest.digest())
        }
    } catch (_: Exception) {
        null
    }

    private fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (index in bytes.indices) {
            val value = bytes[index].toInt() and 0xFF
            chars[index * 2] = HEX[value ushr 4]
            chars[index * 2 + 1] = HEX[value and 0x0F]
        }
        return String(chars)
    }

    companion object {
        private const val BUFFER_BYTES = 64 * 1024
        private const val HEX = "0123456789abcdef"
    }
}
