package org.bonchhub.community.feature.settings

import org.bonchhub.community.feature.settings.domain.AppIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AppIconCatalogTest {
    private val aliases: List<Element> = declarations("activity-alias")

    @Test
    fun `every alias the catalog names is declared, and nothing else is`() {
        assertEquals(AppIcon.entries.map { it.alias }, aliases.map { it.name })
    }

    @Test
    fun `exactly one alias ships enabled, and it is the one that says so`() {
        val enabled = aliases.filter { it.attribute("enabled") == "true" }.map { it.name }

        assertEquals(AppIcon.entries.filter { it.shipsEnabled }.map { it.alias }, enabled)
        assertEquals(1, enabled.size)
    }

    @Test
    fun `the default is the icon the manifest ships enabled`() {
        val shipped = aliases.single { it.attribute("enabled") == "true" }.name

        assertEquals(shipped, AppIcon.Default.alias)
    }

    @Test
    fun `every alias is a launcher entry`() {
        val withoutLauncher = aliases.filterNot { it.isLauncher() }.map { it.name }

        assertEquals(emptyList<String>(), withoutLauncher)
    }

    @Test
    fun `the activity behind the aliases is not itself a launcher entry`() {
        val launchers = declarations("activity").filter { it.isLauncher() }.map { it.name }

        assertEquals(emptyList<String>(), launchers)
    }

    private fun Element.isLauncher(): Boolean =
        getElementsByTagName("category").elements()
            .any { it.attribute("name") == "android.intent.category.LAUNCHER" }

    private val Element.name: String get() = attribute("name")

    private fun Element.attribute(name: String): String =
        getAttributeNS("http://schemas.android.com/apk/res/android", name)

    private fun NodeList.elements(): List<Element> = (0 until length).mapNotNull { item(it) as? Element }

    private companion object {
        fun declarations(tag: String): List<Element> {
            val manifest = File("src/main/AndroidManifest.xml")
            assertTrue(
                "the manifest is read relative to the module directory (${manifest.absolutePath})",
                manifest.exists(),
            )
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            return factory.newDocumentBuilder().parse(manifest)
                .getElementsByTagName(tag)
                .let { list -> (0 until list.length).mapNotNull { list.item(it) as? Element } }
        }
    }
}
