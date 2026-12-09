package io.github.nischaljs.hisab.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountTest {

    @Test
    fun readsWholeRupees() = assertEquals(45_000L, parsePaisa("450"))

    @Test
    fun readsLakhGrouping() = assertEquals(10_000_050L, parsePaisa("1,00,000.50"))

    @Test
    fun padsSingleDecimal() = assertEquals(45_050L, parsePaisa("450.5"))

    @Test
    fun readsDevanagariDigits() = assertEquals(120_000L, parsePaisa("१,२००"))

    @Test
    fun rejectsThreeDecimals() = assertNull(parsePaisa("450.505"))

    @Test
    fun rejectsText() = assertNull(parsePaisa("NPR"))

    @Test
    fun rejectsEmpty() = assertNull(parsePaisa(""))
}
