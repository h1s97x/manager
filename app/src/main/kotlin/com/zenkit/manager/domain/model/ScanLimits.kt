package com.zenkit.manager.domain.model

/**
 * 扫描上限配置：限制遍历文件数、驻留内存的文件记录数与各类建议条数，
 * 避免大目录量下扫描耗时与内存无界增长。默认使用增强档。
 */
data class ScanLimits(
    val maxScannedFiles: Int = DEFAULT_MAX_SCANNED_FILES,
    val maxFilesKept: Int = DEFAULT_MAX_FILES_KEPT,
    val maxLargeFiles: Int = DEFAULT_MAX_LARGE_FILES,
    val maxCacheSuggestions: Int = DEFAULT_MAX_CACHE_SUGGESTIONS,
    val maxEmptyDirSuggestions: Int = DEFAULT_MAX_EMPTY_DIR_SUGGESTIONS,
    val maxScanDepth: Int = DEFAULT_MAX_SCAN_DEPTH,
) {
    init {
        require(maxScannedFiles > 0) { "maxScannedFiles must be positive" }
        require(maxFilesKept > 0) { "maxFilesKept must be positive" }
        require(maxLargeFiles > 0) { "maxLargeFiles must be positive" }
        require(maxCacheSuggestions > 0) { "maxCacheSuggestions must be positive" }
        require(maxEmptyDirSuggestions > 0) { "maxEmptyDirSuggestions must be positive" }
        require(maxScanDepth > 0) { "maxScanDepth must be positive" }
    }

    companion object {
        const val DEFAULT_MAX_SCANNED_FILES: Int = 200_000
        const val DEFAULT_MAX_FILES_KEPT: Int = 40_000
        const val DEFAULT_MAX_LARGE_FILES: Int = 200
        const val DEFAULT_MAX_CACHE_SUGGESTIONS: Int = 50
        const val DEFAULT_MAX_EMPTY_DIR_SUGGESTIONS: Int = 100
        const val DEFAULT_MAX_SCAN_DEPTH: Int = 32

        /** 标准档：沿用早期 0.0.1 上限，适合低内存设备。 */
        val STANDARD = ScanLimits(
            maxScannedFiles = 80_000,
            maxFilesKept = 20_000,
            maxLargeFiles = 100,
            maxCacheSuggestions = 30,
            maxEmptyDirSuggestions = 50,
            maxScanDepth = 24,
        )

        /** 增强档（默认）：更高的遍历、保留与深度上限，有界堆仍保证内存上限可控。 */
        val ENHANCED = ScanLimits()
    }
}
