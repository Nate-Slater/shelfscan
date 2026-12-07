package com.roaringbear.shelfscan.value

import com.roaringbear.shelfscan.data.Condition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValueEstimatorTest {

    @Test
    fun `list price drives the estimate for good condition`() {
        val estimate = ValueEstimator.estimate(
            listPriceUsd = 20.0,
            condition = Condition.GOOD,
            publishedYear = 2015,
            pageCount = 320
        )
        // 20.0 * 0.33 = 6.60, band 60% / 150%
        assertEquals(6.60, estimate.midUsd, 0.001)
        assertEquals(3.96, estimate.lowUsd, 0.001)
        assertEquals(9.90, estimate.highUsd, 0.001)
        assertEquals(ValueEstimator.Confidence.MEDIUM, estimate.confidence)
        assertEquals("Publisher list price", estimate.basis)
    }

    @Test
    fun `condition changes value without changing the basis`() {
        val likeNew = ValueEstimator.estimate(20.0, Condition.LIKE_NEW, 2015, 320)
        val poor = ValueEstimator.estimate(20.0, Condition.POOR, 2015, 320)
        assertTrue(likeNew.midUsd > poor.midUsd)
        assertEquals(11.00, likeNew.midUsd, 0.001)
        assertEquals(1.60, poor.midUsd, 0.001)
    }

    @Test
    fun `missing list price falls back to a paperback baseline`() {
        val estimate = ValueEstimator.estimate(null, Condition.GOOD, 2018, 280)
        assertEquals(14.0 * 0.33, estimate.midUsd, 0.001)
        assertEquals(ValueEstimator.Confidence.LOW, estimate.confidence)
    }

    @Test
    fun `long editions use the hardcover baseline`() {
        val estimate = ValueEstimator.estimate(null, Condition.GOOD, 2018, 620)
        assertEquals(24.0 * 0.33, estimate.midUsd, 0.001)
        assertTrue(estimate.basis.contains("Long-format"))
    }

    @Test
    fun `pre 1950 books get an age premium`() {
        val antique = ValueEstimator.estimate(null, Condition.GOOD, 1930, 300)
        assertEquals(8.61, antique.midUsd, 0.001)
        assertTrue(antique.basis.contains("Pre-1950"))
    }

    @Test
    fun `silly list prices are ignored`() {
        val estimate = ValueEstimator.estimate(9999.0, Condition.GOOD, 2018, 100)
        assertEquals(14.0 * 0.33, estimate.midUsd, 0.001)
    }

    @Test
    fun `band is always ordered low mid high`() {
        val estimate = ValueEstimator.estimate(18.5, Condition.VERY_GOOD, 2001, 400)
        assertTrue(estimate.lowUsd < estimate.midUsd)
        assertTrue(estimate.midUsd < estimate.highUsd)
    }
}

class ConditionTest {

    @Test
    fun `factors decrease with wear`() {
        val factors = Condition.entries.map { it.resaleFactor }
        assertEquals(factors.sortedDescending(), factors)
        assertTrue(factors.all { it in 0.0..1.0 })
    }

    @Test
    fun `unknown names fall back to good`() {
        assertEquals(Condition.GOOD, Condition.fromName(null))
        assertEquals(Condition.GOOD, Condition.fromName("MINT"))
        assertEquals(Condition.POOR, Condition.fromName("POOR"))
    }
}
