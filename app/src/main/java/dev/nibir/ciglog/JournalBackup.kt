package dev.nibir.ciglog

import java.io.*
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.LocalDate

/** Versioned data only. Device permissions, reminders and install settings never travel. */
object JournalBackup {
    private const val VERSION = 2
    private const val MAX_ROWS = 250_000
    private const val MAX_BYTES = 32 * 1024 * 1024

    fun write(data: JournalState, destination: OutputStream) {
        val digest = MessageDigest.getInstance("SHA-256")
        val out = DataOutputStream(DigestOutputStream(destination, digest))
        require(listOf(data.entries.size, data.plans.size, data.checks.size, data.pauses.size, data.prices.size, data.experiments.size)
            .all { it <= MAX_ROWS })
        with(out) {
            writeUTF("CigLog")
            writeInt(VERSION)
            writeInt(data.options.start)
            writeInt(data.options.length)
            writeInt(data.entries.size)
            data.entries.forEach { writeLong(it.id); writeLong(it.millis); writeUTF(it.tag.orEmpty()) }
            writeInt(data.plans.size)
            data.plans.forEach {
                writeUTF(it.from.toString())
                writeUTF(it.focus.name)
                writeInt(it.value)
                writeInt(it.end)
                writeUTF(it.review?.toString().orEmpty())
                writeBoolean(it.quiet)
                writeBoolean(it.paused)
                writeUTF(it.quit?.toString().orEmpty())
                writeUTF(it.reason)
            }
            writeInt(data.checks.size)
            data.checks.forEach { (date, stamp) -> writeUTF(date.toString()); writeUTF(stamp) }
            writeInt(data.pauses.size)
            data.pauses.forEach {
                writeLong(it.id)
                writeLong(it.start)
                writeLong(it.deadline)
                writeInt(it.length)
                writeUTF(it.activity.name)
                writeUTF(it.outcome.name)
                writeLong(it.entryId ?: 0)
            }
            writeInt(data.prices.size)
            data.prices.forEach {
                writeUTF(it.from.toString())
                writeUTF(it.amount.toPlainString())
                writeUTF(it.currency)
                writeInt(it.size)
            }
            writeInt(data.experiments.size)
            data.experiments.forEach {
                writeUTF(it.start.toString())
                writeUTF(it.trial.name)
                writeInt(it.minute)
            }
            require(size() <= MAX_BYTES)
            flush()
        }
        destination.write(digest.digest())
    }

    fun read(source: InputStream): JournalState {
        val digest = MessageDigest.getInstance("SHA-256")
        val bounded = object : FilterInputStream(source) {
            var remaining = MAX_BYTES + 33
            override fun read(): Int {
                require(remaining-- > 0)
                return super.read()
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                require(len <= remaining)
                val n = super.read(b, off, len)
                if (n > 0) remaining -= n
                return n
            }
        }
        val stream = DigestInputStream(bounded, digest)
        val input = DataInputStream(stream)
        fun checkedDate(raw: String) = LocalDate.parse(raw).also { require(it.year in 1..9999) }
        fun date() = checkedDate(input.readUTF())
        fun optionalDate() = input.readUTF().ifEmpty { null }?.let(::checkedDate)
        fun count() = input.readInt().also { require(it in 0..MAX_ROWS) }
        fun id() = input.readLong().also { require(it in 1 until Long.MAX_VALUE) }
        fun timestamp() = input.readLong().also { require(it in -62135596800000L..253402300799999L) }
        with(input) {
            require(readUTF() == "CigLog")
            val version = readInt()
            require(version in 1..VERSION)
            val options = TrackingOptions(readInt(), readInt())
            val entries = List(count()) {
                Entry(id(), timestamp(), readUTF().ifEmpty { null }?.also { require(it in contexts) })
            }
            val plans = List(count()) {
                Plan(date(), Focus.valueOf(readUTF()), readInt(), readInt(), optionalDate(),
                    readBoolean(), readBoolean(), optionalDate(), readUTF())
            }
            val checks = List(count()) { date() to readUTF().also { require(it.isEmpty() || it.length == 44) } }
            val pauses = List(count()) {
                Pause(id(), timestamp(), timestamp(), readInt(), ActivityChoice.valueOf(readUTF()),
                    Outcome.valueOf(readUTF()), readLong().takeUnless { it == 0L })
            }
            val prices = List(count()) {
                Price(date(), readUTF().also { require(it.length <= 17) }.toBigDecimal(), readUTF(), readInt())
            }
            val experiments = if (version == 1) emptyList() else List(count()) {
                Experiment(date(), Trial.valueOf(readUTF()), readInt())
            }.sortedByDescending { it.start }
            require(experiments.zipWithNext().all { (later, earlier) -> earlier.end < later.start })
            stream.on(false)
            val expected = ByteArray(32)
            readFully(expected)
            require(read() == -1 && MessageDigest.isEqual(digest.digest(), expected))
            val entryIds = entries.mapTo(HashSet()) { it.id }
            require(entryIds.size == entries.size)
            for (pause in pauses) {
                when (pause.outcome) {
                    Outcome.Logged -> require(pause.entryId in entryIds)
                    Outcome.Closed -> require(pause.entryId == null || pause.entryId in 1 until Long.MAX_VALUE)
                    else -> require(pause.entryId == null)
                }
            }
            require(plans.distinctBy { it.from }.size == plans.size)
            require(checks.toMap().size == checks.size)
            require(pauses.distinctBy { it.id }.size == pauses.size && pauses.count { it.outcome == Outcome.Open } <= 1)
            require(prices.distinctBy { it.from }.size == prices.size)
            return JournalState(entries, plans, checks.toMap(), pauses, prices, options, experiments)
        }
    }
}
