package com.roaringbear.shelfscan.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextScanParserTest {

    @Test
    fun `reads title, byline and isbn from a copyright page`() {
        val text = """
            PRIDE AND PREJUDICE
            by Jane Austen
            ISBN 978-0-306-40615-7
            Printed in the United States
        """.trimIndent()

        val parsed = TextScanParser.parse(text)

        assertEquals("PRIDE AND PREJUDICE", parsed.titleGuess)
        assertEquals("Jane Austen", parsed.authorGuess)
        assertEquals(listOf("9780306406157"), parsed.isbns)
    }

    @Test
    fun `isbn ten is normalised to thirteen`() {
        val parsed = TextScanParser.parse("Some Title\nISBN 0-306-40615-2")
        assertEquals(listOf("9780306406157"), parsed.isbns)
    }

    @Test
    fun `noise lines are not chosen as the title`() {
        val parsed = TextScanParser.parse(
            """
            Copyright 1998 Penguin Books
            All rights reserved
            THE LONG ROAD HOME
            """.trimIndent()
        )
        assertEquals("THE LONG ROAD HOME", parsed.titleGuess)
    }

    @Test
    fun `text without letters has no title guess`() {
        val parsed = TextScanParser.parse("1234 5678 9012")
        assertNull(parsed.titleGuess)
    }

    @Test
    fun `no isbn means an empty list`() {
        val parsed = TextScanParser.parse("A BOOK WITH NO BARCODE")
        assertTrue(parsed.isbns.isEmpty())
    }

    @Test
    fun `author guess is optional`() {
        val parsed = TextScanParser.parse("A BOOK WITHOUT A BYLINE")
        assertNull(parsed.authorGuess)
    }
}
