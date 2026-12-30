package com.zenkit.manager.ui

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 校验默认中文资源与各本地化资源 key 完全对齐，占位符参数一致，
 * 并确保源码中引用的字符串资源都存在。
 */
class StringResourcesTest {

    private val localeDirs = listOf("values", "values-en", "values-zh-rTW", "values-ja", "values-ko")
    private val placeholderRegex = Regex("%(\\d+)\\$([sd])")

    private fun moduleDir(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "src/main/res").isDirectory) return dir
            dir = dir.parentFile
        }
        error("无法定位模块目录（未找到 src/main/res）")
    }

    private fun parseStrings(file: File): List<Pair<String, String>> {
        val factory = DocumentBuilderFactory.newInstance()
        val doc = factory.newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val result = mutableListOf<Pair<String, String>>()
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as Element
            result += element.getAttribute("name") to element.textContent
        }
        return result
    }

    private fun placeholdersOf(value: String): Set<String> =
        placeholderRegex.findAll(value).map { "${it.groupValues[1]}:${it.groupValues[2]}" }.toSet()

    @Test
    fun allLocaleDirectoriesExist() {
        val resDir = File(moduleDir(), "src/main/res")
        for (locale in localeDirs) {
            val strings = File(File(resDir, locale), "strings.xml")
            assertTrue(strings.isFile, "缺少资源文件：${strings.path}")
        }
    }

    @Test
    fun allLocalesHaveIdenticalKeySetsWithoutDuplicatesOrBlankValues() {
        val resDir = File(moduleDir(), "src/main/res")
        val defaultEntries = parseStrings(File(File(resDir, "values"), "strings.xml"))
        val defaultKeys = defaultEntries.map { it.first }
        assertEquals(defaultKeys.size, defaultKeys.toSet().size, "默认资源存在重复 key")
        assertFalse(defaultKeys.contains(""), "存在空 key")
        assertTrue(defaultEntries.all { it.second.isNotBlank() }, "默认资源存在空文案")

        for (locale in localeDirs.drop(1)) {
            val entries = parseStrings(File(File(resDir, locale), "strings.xml"))
            val keys = entries.map { it.first }
            assertEquals(keys.size, keys.toSet().size, "$locale 存在重复 key")
            assertEquals(
                defaultKeys.toSet(),
                keys.toSet(),
                "$locale 与默认资源的 key 集合不一致：" +
                    "缺少=${defaultKeys.toSet() - keys.toSet()}，多出=${keys.toSet() - defaultKeys.toSet()}",
            )
            assertTrue(entries.all { it.second.isNotBlank() }, "$locale 存在空文案")
            assertTrue(defaultEntries.size == entries.size, "$locale 条目数与默认资源不一致")
        }
    }

    @Test
    fun placeholdersMatchAcrossLocales() {
        val resDir = File(moduleDir(), "src/main/res")
        val defaults = parseStrings(File(File(resDir, "values"), "strings.xml")).toMap()
        for (locale in localeDirs.drop(1)) {
            val entries = parseStrings(File(File(resDir, locale), "strings.xml"))
            for ((key, value) in entries) {
                val expected = placeholdersOf(defaults.getValue(key))
                assertEquals(
                    expected,
                    placeholdersOf(value),
                    "$locale 中 $key 的占位符与默认资源不一致：默认=$expected，实际=${placeholdersOf(value)}",
                )
            }
        }
        // 带占位符的字符串应使用从 1 开始的连续序号，避免翻译时漏参或错位。
        for ((key, value) in defaults) {
            val indices = placeholderRegex.findAll(value).map { it.groupValues[1].toInt() }.toSet()
            if (indices.isNotEmpty()) {
                assertEquals(
                    (1..indices.size).toSet(),
                    indices,
                    "默认资源 $key 的占位符序号不连续：$indices",
                )
            }
        }
    }

    @Test
    fun appNameExistsInAllLocales() {
        val resDir = File(moduleDir(), "src/main/res")
        for (locale in localeDirs) {
            val entries = parseStrings(File(File(resDir, locale), "strings.xml")).toMap()
            assertTrue(entries["app_name"]?.isNotBlank() == true, "$locale 缺少 app_name 或为空")
        }
    }

    @Test
    fun sourceReferencedStringResourcesExist() {
        val module = moduleDir()
        val resDir = File(module, "src/main/res")
        val defaultKeys = parseStrings(File(File(resDir, "values"), "strings.xml")).map { it.first }.toSet()
        val refRegex = Regex("""R\.string\.([a-zA-Z0-9_]+)""")
        val referenced = mutableSetOf<String>()
        val sourceRoot = File(module, "src/main/kotlin")
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            refRegex.findAll(file.readText()).forEach { match ->
                referenced += match.groupValues[1]
            }
        }
        assertTrue(referenced.isNotEmpty(), "未在源码中找到 R.string 引用")
        val missing = referenced - defaultKeys
        assertTrue(missing.isEmpty(), "源码引用了不存在的字符串资源：$missing")
    }
}
