package com.ogneliss.dialer.ui.theme

import androidx.compose.ui.text.font.FontWeight
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Семейство, насыщенность и ось — из самого файла шрифта (2.12.0). */
class FontFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `шрифт приложения читается - Roboto, 500, прямой, без оси`() {
        val font = FontFile.read(File("src/main/res/font/roboto_medium.ttf"))
        assertEquals(FontFile("Roboto", 500, italic = false, weights = null), font)
    }

    @Test
    fun `вариативный файл отдаёт все начертания оформления, обычный - одно`() {
        val variable = write("Some_Name.ttf", "Пример Sans", weight = 400, axis = 300..800)
        assertEquals(300..800, FontFile.read(variable)?.weights)
        assertEquals(
            listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold),
            DeviceFonts.weightsOf(variable)
        )
        assertEquals(listOf(FontWeight.Light), DeviceFonts.weightsOf(write("Brand_Sans_Light.ttf", "Brand Sans Light", weight = 300)))
    }

    @Test
    fun `подпись - имя из файла без слов начертания`() {
        val light = write("HarmonyOS_Sans_Light.ttf", "HarmonyOS Sans Light", weight = 300)
        assertEquals("HarmonyOS Sans", DeviceFonts.nameOf(light.path))
        assertEquals("Roboto Condensed", FontFile.withoutStyle("Roboto Condensed Medium Italic"))
        // Имя из одного слова начертания остаётся именем
        assertEquals("Black", FontFile.withoutStyle("Black"))
    }

    @Test
    fun `не шрифт - ничего, а подпись и начертание - по имени файла`() {
        val broken = folder.newFile("NotoSerif-Bold.ttf").apply { writeText("это не шрифт") }
        assertNull(FontFile.read(broken))
        assertNull(FontFile.read(File(folder.root, "нет такого.ttf")))
        assertEquals("Noto Serif", DeviceFonts.nameOf(broken.path))
        assertEquals(listOf(FontWeight.Bold), DeviceFonts.weightsOf(broken))
    }

    /** Файл из одних заголовков: name, OS/2 и, если есть ось, fvar. */
    private fun write(name: String, family: String, weight: Int, axis: IntRange? = null): File {
        fun bytes(block: DataOutputStream.() -> Unit) = ByteArrayOutputStream().also { DataOutputStream(it).block() }.toByteArray()
        val text = family.toByteArray(Charsets.UTF_16BE)
        val tables = buildList {
            add("name" to bytes {
                listOf(0, 1, 18).forEach(::writeShort)
                listOf(3, 1, 0x409, 1, text.size, 0).forEach(::writeShort)
                write(text)
            })
            add("OS/2" to ByteArray(78).also { it[4] = (weight shr 8).toByte(); it[5] = weight.toByte() })
            if (axis != null) add("fvar" to bytes {
                listOf(1, 0, 16, 2, 1, 20, 0, 4).forEach(::writeShort)
                writeBytes("wght")
                listOf(axis.first, weight, axis.last).forEach { writeInt(it shl 16) }
                writeInt(0)
            })
        }
        var at = 12 + 16 * tables.size
        return File(folder.root, name).apply {
            writeBytes(bytes {
                writeInt(0x00010000)
                listOf(tables.size, 0, 0, 0).forEach(::writeShort)
                tables.forEach { (tag, body) ->
                    writeBytes(tag); writeInt(0); writeInt(at); writeInt(body.size)
                    at += body.size
                }
                tables.forEach { write(it.second) }
            })
        }
    }
}
