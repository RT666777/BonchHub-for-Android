package org.bonchhub.community.core.time

import java.util.concurrent.atomic.AtomicLong

object ReadSequence {
    private val counter = AtomicLong()

    fun next(): Long = counter.incrementAndGet()
}
