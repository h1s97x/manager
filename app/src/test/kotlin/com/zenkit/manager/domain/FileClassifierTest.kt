package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRules
import kotlin.test.Test
import kotlin.test.assertEquals

class FileClassifierTest {
    @Test
    fun classifiesImageExtensionsCaseInsensitively() {
        assertEquals(StorageCategory.IMAGES, StorageRules.classify("photo.JPG"))
        assertEquals(StorageCategory.IMAGES, StorageRules.classify("banner.webp"))
        assertEquals(StorageCategory.IMAGES, StorageRules.classify("scan.heic"))
    }

    @Test
    fun classifiesVideoAudioDocumentPackageExtensions() {
        assertEquals(StorageCategory.VIDEOS, StorageRules.classify("movie.mp4"))
        assertEquals(StorageCategory.VIDEOS, StorageRules.classify("clip.MKV"))
        assertEquals(StorageCategory.AUDIOS, StorageRules.classify("song.flac"))
        assertEquals(StorageCategory.AUDIOS, StorageRules.classify("voice.m4a"))
        assertEquals(StorageCategory.DOCUMENTS, StorageRules.classify("report.pdf"))
        assertEquals(StorageCategory.DOCUMENTS, StorageRules.classify("notes.md"))
        assertEquals(StorageCategory.PACKAGES, StorageRules.classify("manager.apk"))
        assertEquals(StorageCategory.PACKAGES, StorageRules.classify("bundle.apks"))
    }

    @Test
    fun fallsBackToOtherForUnknownOrMissingExtension() {
        assertEquals(StorageCategory.OTHER, StorageRules.classify("archive.zip"))
        assertEquals(StorageCategory.OTHER, StorageRules.classify("README"))
        assertEquals(StorageCategory.OTHER, StorageRules.classify(".nomedia"))
        assertEquals(StorageCategory.OTHER, StorageRules.classify("trailing."))
        assertEquals(StorageCategory.OTHER, StorageRules.classify(""))
    }
}
