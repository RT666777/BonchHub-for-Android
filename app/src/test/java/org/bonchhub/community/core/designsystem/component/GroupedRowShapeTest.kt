package org.bonchhub.community.core.designsystem.component

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupedRowShapeTest {
    private val outer = CornerSize(BonchListDefaults.OuterCorner)
    private val joint = CornerSize(BonchListDefaults.JointCorner)

    private fun shape(index: Int, count: Int) = BonchListDefaults.rowShape(index, count)

    private fun assertCorners(
        shape: RoundedCornerShape,
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomStart: CornerSize,
        bottomEnd: CornerSize,
    ) {
        assertEquals(topStart, shape.topStart)
        assertEquals(topEnd, shape.topEnd)
        assertEquals(bottomStart, shape.bottomStart)
        assertEquals(bottomEnd, shape.bottomEnd)
    }

    @Test
    fun `a lone row is rounded on all four corners`() {
        assertCorners(shape(index = 0, count = 1), outer, outer, outer, outer)
    }

    @Test
    fun `the first row of a group is rounded at the top only`() {
        assertCorners(shape(index = 0, count = 4), outer, outer, joint, joint)
    }

    @Test
    fun `the last row of a group is rounded at the bottom only`() {
        assertCorners(shape(index = 3, count = 4), joint, joint, outer, outer)
    }

    @Test
    fun `a row in the middle keeps every corner at the joint`() {
        assertCorners(shape(index = 1, count = 4), joint, joint, joint, joint)
        assertCorners(shape(index = 2, count = 4), joint, joint, joint, joint)
    }

    @Test
    fun `both rows of a pair are ends`() {
        assertCorners(shape(index = 0, count = 2), outer, outer, joint, joint)
        assertCorners(shape(index = 1, count = 2), joint, joint, outer, outer)
    }

    @Test
    fun `an index past the end is still treated as the last row`() {
        assertCorners(shape(index = 9, count = 3), joint, joint, outer, outer)
        assertCorners(shape(index = -1, count = 3), outer, outer, joint, joint)
    }
}
