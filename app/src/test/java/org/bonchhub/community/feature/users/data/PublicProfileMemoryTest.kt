package org.bonchhub.community.feature.users.data

import org.bonchhub.community.feature.users.domain.PublicUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PublicProfileMemoryTest {
    private val memory = PublicProfileMemory()

    @Test
    fun `a row the directory was given is what the profile opens with`() {
        memory.remember(listOf(user("a", "Аркадий Белов")))

        assertEquals("Аркадий Белов", memory["a"]?.displayName)
    }

    @Test
    fun `somebody who was never listed is not invented`() {
        memory.remember(listOf(user("a", "Аркадий Белов")))

        assertNull(memory["b"])
    }

    @Test
    fun `a second copy replaces the first rather than being kept beside it`() {
        memory.remember(listOf(user("a", "Аркадий Белов", status = "на паре")))
        memory.remember(listOf(user("a", "Аркадий Белов", status = "уехал домой")))

        assertEquals("уехал домой", memory["a"]?.status)
    }

    @Test
    fun `the oldest rows are dropped once the cap is reached`() {
        val overflow = PublicProfileMemory.MAX_ENTRIES + 5
        memory.remember((1..overflow).map { user("user-$it", "Студент $it") })

        assertNull("the first row should have been evicted", memory["user-1"])
        assertNotNull(memory["user-$overflow"])
    }

    @Test
    fun `a page seen twice does not push anybody out`() {
        val page = (1..PublicProfileMemory.MAX_ENTRIES).map { user("user-$it", "Студент $it") }
        memory.remember(page)
        memory.remember(page)

        assertNotNull(memory["user-1"])
        assertNotNull(memory["user-${PublicProfileMemory.MAX_ENTRIES}"])
    }

    private fun user(id: String, name: String, status: String? = null) = PublicUser(
        userId = id,
        displayName = name,
        firstName = name.substringBefore(' '),
        lastName = name.substringAfter(' ', ""),
        status = status,
        about = null,
        avatarUrl = null,
        emoji = null,
        badges = emptyList(),
        roles = emptyList(),
    )
}
