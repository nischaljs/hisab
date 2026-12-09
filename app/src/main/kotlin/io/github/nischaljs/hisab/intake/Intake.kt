package io.github.nischaljs.hisab.intake

import io.github.nischaljs.hisab.ledger.Ledger
import io.github.nischaljs.hisab.ledger.Review
import io.github.nischaljs.hisab.parser.Message
import io.github.nischaljs.hisab.parser.Reading
import io.github.nischaljs.hisab.parser.Template
import io.github.nischaljs.hisab.parser.Transaction
import io.github.nischaljs.hisab.parser.learn
import io.github.nischaljs.hisab.parser.read
import java.util.concurrent.Executors

class Intake(private val ledgerProvider: () -> Ledger) {

    private val worker = Executors.newSingleThreadExecutor()
    private val ledger get() = ledgerProvider()

    fun receive(messages: List<Message>, done: () -> Unit = {}) = enqueue(done) {
        messages.forEach { message -> runCatching { handle(message) } }
    }

    fun confirm(review: Review, transaction: Transaction, categoryId: Long, done: () -> Unit = {}) = enqueue(done) {
        val message = review.toMessage()
        learn(message, transaction)?.let { ledger.saveTemplate(review.sender, it.encode(), System.currentTimeMillis()) }
        ledger.book(message, transaction, categoryId)
        transaction.counterparty?.let { ledger.rememberCategory(it, categoryId) }
        ledger.dropReview(review.id)
        settleWaitingReviews()
    }

    fun dismiss(review: Review, ignoreSender: Boolean) = enqueue {
        if (ignoreSender) ledger.ignoreSender(review.sender) else ledger.dropReview(review.id)
    }

    fun guess(review: Review): Transaction? =
        when (val reading = read(review.toMessage(), templatesFor(review.sender))) {
            is Reading.Known -> reading.transaction
            is Reading.Guess -> reading.transaction
            Reading.Ignored -> null
        }

    fun later(task: () -> Unit) = enqueue(task = task)

    private fun handle(message: Message) {
        if (ledger.isIgnored(message.sender)) return
        if (!ledger.markSeen(message.fingerprint(), message.receivedAt)) return
        when (val reading = read(message, templatesFor(message.sender))) {
            is Reading.Known -> ledger.book(message, reading.transaction)
            is Reading.Guess -> ledger.queueReview(message.sender, message.body, message.receivedAt)
            Reading.Ignored -> Unit
        }
    }

    private fun settleWaitingReviews() {
        ledger.reviews().forEach { review ->
            val reading = read(review.toMessage(), templatesFor(review.sender))
            if (reading is Reading.Known) {
                ledger.book(review.toMessage(), reading.transaction)
                ledger.dropReview(review.id)
            }
        }
    }

    private fun templatesFor(sender: String) = ledger.templates(sender).mapNotNull { Template.decode(it) }

    private fun enqueue(done: () -> Unit = {}, task: () -> Unit) = worker.execute {
        try {
            task()
        } finally {
            done()
        }
    }
}

internal fun Review.toMessage() = Message(sender, body, receivedAt)
