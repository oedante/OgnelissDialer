package com.ogneliss.dialer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Свой регион или чужой (2.11.13, RegionMatch): строки — как в реестре Россвязи. */
class RegionMatchTest {

    @Test
    fun `тот же субъект — свой, с городом и районом тоже`() {
        assertEquals(true, RegionMatch.same("г. Фролово, Волгоградская обл.", "Волгоградская область"))
        assertEquals(true, RegionMatch.same("р-н Лужский, Ленинградская обл.", "Город Санкт-Петербург"))
        assertEquals(true, RegionMatch.same("г. Москва", "Московская обл."))
    }

    @Test
    fun `соседние по названию субъекты — разные`() {
        assertEquals(false, RegionMatch.same("Красноярский край", "Краснодарский край"))
        assertEquals(false, RegionMatch.same("Республика Алтай", "г. Бийск, Алтайский край"))
        assertEquals(false, RegionMatch.same("Республика Мордовия", "Волгоградская обл."))
        assertEquals(false, RegionMatch.same("Сахалинская обл.", "Республика Саха (Якутия)"))
    }

    @Test
    fun `без субъекта и федеральный — не знаем`() {
        assertNull(RegionMatch.same("г.о. Щелково", "Московская обл."))
        assertNull(RegionMatch.same("Российская Федерация", "Московская обл."))
        assertNull(RegionMatch.same(null, "Московская обл."))
        assertNull(RegionMatch.same("Тверская обл.", null))
    }

    @Test
    fun `субъект — первое значимое слово, семь букв`() {
        assertEquals(setOf("кабарди"), RegionMatch.subjects("Республика Кабардино-Балкарская"))
        assertEquals(setOf("ханты"), RegionMatch.subjects("Ханты-Мансийский АО - Югра"))
        assertEquals(setOf("крым", "севасто"), RegionMatch.subjects("Республика Крым, Город Севастополь"))
    }
}
