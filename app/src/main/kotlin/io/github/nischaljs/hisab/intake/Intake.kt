package io.github.nischaljs.hisab.intake

import android.util.Log
import io.github.nischaljs.hisab.ledger.Ledger
import io.github.nischaljs.hisab.ledger.Review
import io.github.nischaljs.hisab.parser.Message
import io.github.nischaljs.hisab.parser.Reading
import io.github.nischaljs.hisab.parser.Template
import io.github.nischaljs.hisab.parser.Transaction
import io.github.nischaljs.hisab.parser.learn
import io.github.nischaljs.hisab.parser.read
import java.util.concurrent.Executors
import java.util.concurrent.Future

class Intake(private val ledgerProvider: () -> Ledger) {

    private val worker = Executors.newSingleThreadExecutor()
    private val ledger get() = ledgerProvider()

    fun receive(messages: List<Message>, done: () -> Unit = {}): Future<*> = enqueue(done) {
        messages.forEach { message ->
            runCatching { handle(message) }.onFailure { Log.w(TAG, "Could not read a message from ${message.sender}", it) }
        }
    }

    fun confirm(review: Review, transaction: Transaction, categoryId: Long) = enqueue {
        val message = review.toMessage()
        ledger.atomically<Unit> {
            if (!dropReview(review.id)) return@atomically
            learn(message, transaction)?.let { saveTemplate(review.sender, it.encode(), System.currentTimeMillis()) }
            book(message, transaction, categoryId)
            transaction.counterparty?.let { rememberCategory(it, categoryId) }
        }
        settleWaitingReviews()
    }

    // Re-reads waiting messages with the current rules, so rule changes also clear old cards.
    fun tidy() = enqueue { settleWaitingReviews() }

    fun dismiss(review: Review, ignoreSender: Boolean) = enqueue {
        if (ignoreSender) ledger.ignoreSender(review.sender) else ledger.dropReview(review.id)
    }

    fun guess(review: Review): Transaction? =
        when (val reading = read(review.toMessage(), templatesFor(review.sender))) {
            is Reading.Known -> reading.transaction
            is Reading.Guess -> reading.transaction
            Reading.Ignored -> null
        }

    private fun handle(message: Message) = ledger.atomically<Unit> {
        if (isIgnored(message.sender) || !markSeen(message.fingerprint(), message.receivedAt)) return@atomically
        when (val reading = read(message, templatesFor(message.sender))) {
            is Reading.Known -> book(message, reading.transaction)
            is Reading.Guess -> queueReview(message.sender, message.body, message.receivedAt)
            Reading.Ignored -> Unit
        }
    }

    private fun settleWaitingReviews() = ledger.atomically<Unit> {
        val templates = mutableMapOf<String, List<Template>>()
        reviews().forEach { review ->
            val reading = read(review.toMessage(), templates.getOrPut(review.sender) { templatesFor(review.sender) })
            when (reading) {
                is Reading.Known -> if (dropReview(review.id)) book(review.toMessage(), reading.transaction)
                Reading.Ignored -> dropReview(review.id)
                is Reading.Guess -> Unit
            }
        }
    }

    private fun templatesFor(sender: String) = ledger.templates(sender).mapNotNull { Template.decode(it) }

    private fun enqueue(done: () -> Unit = {}, task: () -> Unit): Future<*> = worker.submit {
        try {
            task()
        } catch (e: Exception) {
            Log.w(TAG, "Intake task failed", e)
        } finally {
            done()
        }
    }

    private companion object {
        const val TAG = "HisabIntake"
    }
}

internal fun Review.toMessage() = Message(sender, body, receivedAt)
