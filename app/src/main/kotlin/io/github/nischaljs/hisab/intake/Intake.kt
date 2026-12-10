package io.github.nischaljs.hisab.intake

import android.util.Log
import io.github.nischaljs.hisab.ledger.Ledger
import io.github.nischaljs.hisab.ledger.Review
import io.github.nischaljs.hisab.parser.Message
import io.github.nischaljs.hisab.parser.Reading
import io.github.nischaljs.hisab.parser.Template
import io.github.nischaljs.hisab.parser.Transaction
import io.github.nischaljs.hisab.parser.canShareAnswer
import io.github.nischaljs.hisab.parser.Direction
import io.github.nischaljs.hisab.parser.formatOf
import io.github.nischaljs.hisab.parser.isNotice
import io.github.nischaljs.hisab.parser.isClearGuess
import io.github.nischaljs.hisab.parser.learn
import io.github.nischaljs.hisab.parser.read
import java.util.concurrent.Executors
import java.util.concurrent.Future

class Intake(private val ledgerProvider: () -> Ledger) {

    private val worker = Executors.newSingleThreadExecutor()
    private val ledger get() = ledgerProvider()

    fun receive(messages: List<Message>, done: () -> Unit = {}): Future<*> = enqueue(done) {
        val templates = mutableMapOf<String, List<Template>>()
        messages.forEach { message ->
            runCatching { handle(message, templates.getOrPut(message.sender) { templatesFor(message.sender) }) }.onFailure { Log.w(TAG, "Could not read a message from ${message.sender}", it) }
        }
    }

    fun confirm(review: Review, transaction: Transaction, categoryId: Long, done: (settled: Int) -> Unit = {}) {
        var settled = 0
        enqueue(done = { done(settled) }) { settled = confirmNow(review, transaction, categoryId) ?: 0 }
    }

    // Null when the message was already handled elsewhere.
    private fun confirmNow(review: Review, transaction: Transaction, categoryId: Long): Int? {
        val message = review.toMessage()
        val waitingBefore = ledger.reviewCountFrom(review.sender)
        val confirmed = ledger.atomically {
            if (!dropReview(review.id)) return@atomically false
            if (source(review.sender) == null) decideSource(review.sender, isMoney = true)
            if (!isNotice(message)) learn(message, transaction)?.let { saveTemplate(review.sender, it.encode(), System.currentTimeMillis()) }
            book(message, transaction, categoryId)
            transaction.counterparty?.let { rememberCategory(it, categoryId) }
            true
        }
        if (!confirmed) return null
        settleWaitingReviews()
        return (waitingBefore - 1 - ledger.reviewCountFrom(review.sender)).coerceAtLeast(0)
    }

    // "Yes, right" on one message of a format also books the others of that format, each with its own amount.
    fun confirmFormat(review: Review, transaction: Transaction, categoryId: Long, done: (settled: Int) -> Unit = {}) {
        var settled = 0
        enqueue(done = { done(settled) }) {
            val format = guess(review)?.let { formatOf(review.toMessage(), it) }
            val others = ledger.reviewsFromMoneySources().filter { it.id != review.id && it.sender == review.sender }
            settled = confirmNow(review, transaction, categoryId) ?: return@enqueue
            if (format == null) return@enqueue
            ledger.atomically<Unit> {
                others.forEach { other ->
                    val message = other.toMessage()
                    val otherGuess = guess(other) ?: return@forEach
                    if (formatOf(message, otherGuess) != format || !canShareAnswer(message, otherGuess, transaction)) return@forEach
                    if (!dropReview(other.id)) return@forEach
                    val sameParty = otherGuess.counterparty != null && otherGuess.counterparty == transaction.counterparty
                    book(message, otherGuess, categoryId.takeIf { sameParty })
                    settled++
                }
            }
        }
    }

    // Re-reads waiting messages with the current rules, so rule changes also clear old cards.
    fun tidy() = enqueue { settleWaitingReviews() }

    fun dismiss(review: Review, notMoneySender: Boolean) = enqueue {
        if (notMoneySender) ledger.decideSource(review.sender, isMoney = false) else ledger.dropReview(review.id)
    }

    // A payment network such as connectIPS can book into the bank account it takes money from.
    fun decideSource(sender: String, isMoney: Boolean, paysFrom: String? = null, linkedAccountId: Long? = null, done: () -> Unit = {}) = enqueue(done) {
        ledger.atomically<Unit> {
            decideSource(sender, isMoney, paysFrom?.let { (busiestAccountOf(it) ?: mainAccountOf(it)).id } ?: linkedAccountId)
        }
        settleWaitingReviews()
    }

    fun guess(review: Review): Transaction? = guess(review, templatesFor(review.sender))

    // Loads each sender's learned formats once, for screens that read many waiting messages.
    fun guessAll(reviews: List<Review>): List<Pair<Review, Transaction?>> {
        val templates = mutableMapOf<String, List<Template>>()
        return reviews.map { it to guess(it, templates.getOrPut(it.sender) { templatesFor(it.sender) }) }
    }

    private fun guess(review: Review, templates: List<Template>): Transaction? =
        when (val reading = read(review.toMessage(), templates)) {
            is Reading.Known -> reading.transaction
            is Reading.Guess -> reading.transaction
            Reading.Ignored -> null
        }

    private fun handle(message: Message, templates: List<Template>) = ledger.atomically<Unit> {
        if (source(message.sender)?.isMoney == false) return@atomically
        val reading = read(message, templates)
        if (!markSeen(message.fingerprint(), message.receivedAt)) {
            reviseSaved(message, reading)
            return@atomically
        }
        when (reading) {
            is Reading.Known -> book(message, reading.transaction)
            is Reading.Guess ->
                if (source(message.sender)?.isMoney == true && isClearGuess(message, reading.transaction)) book(message, reading.transaction)
                else queueReview(message.sender, message.body, message.receivedAt)
            Reading.Ignored -> Unit
        }
    }

    // A message read before: bring its saved entry up to the current rules, if it was saved at all.
    private fun Ledger.reviseSaved(message: Message, reading: Reading) {
        val transaction = when (reading) {
            is Reading.Known -> reading.transaction
            is Reading.Guess -> reading.transaction
            Reading.Ignored -> return
        }
        val signed = if (transaction.direction == Direction.Out) -transaction.paisa else transaction.paisa
        val entryId = smsEntryNear(message.receivedAt, signed) ?: return
        val bankAccountId = source(message.sender)?.accountId ?: busiestAccountOf(message.sender)?.id ?: return
        val counter = walletTransferAccount(bankAccountId, transaction) ?: transaction.counterparty?.let(::categoryFor)
        reviseSmsEntry(entryId, transaction.counterparty, counter)
    }

    private fun settleWaitingReviews() = ledger.atomically<Unit> {
        val templates = mutableMapOf<String, List<Template>>()
        val moneySenders = sources().filter { it.isMoney }.map { it.sender }.toSet()
        reviews().forEach { review ->
            val message = review.toMessage()
            val reading = read(message, templates.getOrPut(review.sender) { templatesFor(review.sender) })
            when (reading) {
                is Reading.Known -> if (dropReview(review.id)) book(message, reading.transaction)
                Reading.Ignored -> dropReview(review.id)
                is Reading.Guess ->
                    if (review.sender in moneySenders && isClearGuess(message, reading.transaction) && dropReview(review.id)) book(message, reading.transaction)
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
