package com.inktalk.ime.asr

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.Collections

class AudioCapturerTest {
    private open class Device : AudioCaptureDevice {
        val releases = AtomicInteger()
        val reads = AtomicInteger()
        override fun start() = Unit
        override fun read(buffer: ByteArray, offset: Int, count: Int): Int { reads.incrementAndGet(); return -6 }
        override fun stop() = Unit
        override fun release() { releases.incrementAndGet() }
    }

    private class Listener : AudioCapturer.Listener {
        val failed = CountDownLatch(1)
        val errors = AtomicInteger()
        val chunks = Collections.synchronizedList(mutableListOf<ByteArray>())
        override fun onChunk(pcm: ByteArray) { chunks += pcm }
        override fun onLevel(level: Int) = Unit
        override fun onError(message: String) { errors.incrementAndGet(); failed.countDown() }
    }

    @Test fun startFailureReleasesExactlyOnceEvenAfterRepeatedStop() {
        val device = object : Device() { override fun start() { error("start failed") } }
        val capture = AudioCapturer({ device }, 8)
        val listener = Listener()
        capture.start(listener)
        assertTrue(listener.failed.await(2, TimeUnit.SECONDS))
        capture.stop(); capture.stop()
        assertEquals(1, device.releases.get())
        assertEquals(1, listener.errors.get())
    }

    @Test fun negativeReadStopsInsteadOfSpinning() {
        val device = Device()
        val capture = AudioCapturer({ device }, 8)
        val listener = Listener()
        capture.start(listener)
        assertTrue(listener.failed.await(2, TimeUnit.SECONDS))
        assertEquals(1, device.reads.get())
        assertEquals(1, device.releases.get())
        assertEquals(1, listener.errors.get())
    }

    @Test fun persistentEmptyReadsAreBounded() {
        val device = object : Device() {
            override fun read(buffer: ByteArray, offset: Int, count: Int): Int { reads.incrementAndGet(); return 0 }
        }
        val listener = Listener()
        AudioCapturer({ device }, 8).start(listener)
        assertTrue(listener.failed.await(2, TimeUnit.SECONDS))
        assertEquals(20, device.reads.get())
        assertEquals(1, device.releases.get())
    }

    @Test fun stopDrainsPartialChunkBeforeReturning() {
        val reading = CountDownLatch(1)
        val releaseRead = CountDownLatch(1)
        val device = object : Device() {
            override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
                reading.countDown()
                check(releaseRead.await(2, TimeUnit.SECONDS))
                buffer[offset] = 1; buffer[offset + 1] = 2
                return 2
            }
        }
        val capture = AudioCapturer({ device }, 8)
        val listener = Listener()
        capture.start(listener)
        assertTrue(reading.await(2, TimeUnit.SECONDS))
        var drained = false
        val stopper = Thread { drained = capture.stop() }
        stopper.start()
        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
            while (stopper.state != Thread.State.TIMED_WAITING && System.nanoTime() < deadline) Thread.yield()
            assertEquals(Thread.State.TIMED_WAITING, stopper.state)
        } finally { releaseRead.countDown() }
        stopper.join(2000)
        assertFalse(stopper.isAlive)
        assertTrue(drained)
        assertEquals(1, listener.chunks.size)
        assertArrayEquals(byteArrayOf(1, 2), listener.chunks.single())
        assertEquals(1, device.releases.get())
        assertEquals(0, listener.errors.get())
    }
}
