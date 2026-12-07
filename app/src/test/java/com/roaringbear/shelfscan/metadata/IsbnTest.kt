package com.roaringbear.shelfscan.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IsbnTest {

    @Test
    fun `valid isbn13 is kept as is`() {
        assertEquals("9780306406157", Isbn.normalize("9780306406157"))
    }

    @Test
    fun `hyphens and spaces are stripped`() {
        assertEquals("9780306406157", Isbn.normalize("978-0-306-40615-7"))
        assertEquals("9780306406157", Isbn.normalize(" 978 0 306 40615 7 "))
    }

    @Test
    fun `bad checksum is rejected`() {
        assertNull(Isbn.normalize("9780306406158"))
    }

    @Test
    fun `wrong length is rejected`() {
        assertNull(Isbn.normalize("12345"))
        assertNull(Isbn.normalize(""))
        assertNull(Isbn.normalize(null))
    }

    @Test
    fun `isbn10 converts to the matching isbn13`() {
        assertEquals("9780306406157", Isbn.toIsbn13("0306406152"))
        assertEquals("9780306406157", Isbn.toIsbn13("0-306-40615-2"))
    }

    @Test
    fun `invalid isbn10 converts to null`() {
        assertNull(Isbn.toIsbn13("0306406153"))
    }

    @Test
    fun `validation helpers agree with the converter`() {
        assertTrue(Isbn.isValidIsbn13("9780306406157"))
        assertTrue(Isbn.isValidIsbn10("0306406152"))
        assertTrue(!Isbn.isValidIsbn10("030640615X"))
    }

    @Test
    fun `pretty keeps 13 digits readable`() {
        assertEquals("978-0-30640-615-7", Isbn.pretty("9780306406157"))
    }
}
