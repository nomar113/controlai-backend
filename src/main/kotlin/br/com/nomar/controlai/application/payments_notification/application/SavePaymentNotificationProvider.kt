package br.com.nomar.controlai.application.payments_notification.application

import br.com.nomar.controlai.application.payment_methods.entrypoint.database.repository.PaymentMethodRepository
import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import br.com.nomar.controlai.application.installments.application.CreateInstallmentsProvider
import br.com.nomar.controlai.application.payment_methods.entrypoint.database.repository.SubCardRepository
import br.com.nomar.controlai.application.payments_notification.entrypoint.database.model.PaymentNotification
import br.com.nomar.controlai.application.payments_notification.entrypoint.database.repository.PaymentNotificationRepository
import br.com.nomar.controlai.domain.budget.gateway.EnsureFutureBudgetGateway
import br.com.nomar.controlai.domain.payments_notifications.gateway.SavePaymentNotificationGateway
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.interceptor.TransactionAspectSupport
import java.time.YearMonth
import java.time.ZoneOffset

@Component
class SavePaymentNotificationProvider(
    private val paymentNotificationRepository: PaymentNotificationRepository,
    private val subCardRepository: SubCardRepository,
    private val paymentMethodRepository: PaymentMethodRepository,
    private val createInstallmentsProvider: CreateInstallmentsProvider,
    private val ensureFutureBudgetGateway: EnsureFutureBudgetGateway,
    private val meterRegistry: MeterRegistry,
): SavePaymentNotificationGateway {

    @Transactional
    fun execute(paymentNotification: PaymentNotification): Result<PaymentNotification> = execute(paymentNotification, null)

    @Transactional
    override fun execute(paymentNotification: PaymentNotification, explicitResponsible: Responsible?): Result<PaymentNotification> {
        return runCatching {
            val digits = paymentNotification.cardLastDigits
            val enriched = applyResponsible(enrichWithPaymentMethod(paymentNotification, digits), explicitResponsible)

            val existingCount = if (digits != null) {
                paymentNotificationRepository
                    .countByGroupIdAndCardLastDigitsAndPurchasedAtAndAmountAndMerchantNameAndNumberOfInstallmentsAndOrigin(
                        groupId = enriched.groupId,
                        cardLastDigits = digits,
                        purchasedAt = enriched.purchasedAt,
                        amount = enriched.amount,
                        merchantName = enriched.merchantName,
                        numberOfInstallments = enriched.numberOfInstallments,
                        origin = enriched.origin,
                    )
            } else {
                paymentNotificationRepository
                    .countByGroupIdAndPaymentMethodIdAndPurchasedAtAndAmountAndMerchantNameAndNumberOfInstallmentsAndOrigin(
                        groupId = enriched.groupId,
                        paymentMethodId = enriched.paymentMethodId,
                        purchasedAt = enriched.purchasedAt,
                        amount = enriched.amount,
                        merchantName = enriched.merchantName,
                        numberOfInstallments = enriched.numberOfInstallments,
                        origin = enriched.origin,
                    )
            }

            require(existingCount == 0L) {
                "Payment notification limit reached for identical payload"
            }

            val saved = paymentNotificationRepository.save(enriched)
            createInstallments(saved)
            saved
        }.onFailure {
            // runCatching swallows the exception into Result.failure, so it never reaches the
            // @Transactional proxy as a thrown RuntimeException; without this, a failure after
            // save() (e.g. installment/budget creation) would still commit the partial write.
            // This matters most for the SQS/SMS path, where this method is the only transaction
            // boundary (the manual endpoint also has its own @Transactional at the controller).
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()
        }
    }

    private fun enrichWithPaymentMethod(
        paymentNotification: PaymentNotification,
        digits: String?,
    ): PaymentNotification {
        if (digits == null || paymentNotification.paymentMethodId != null) {
            return paymentNotification
        }

        // Only the purchase's own group is searched; with several same-digit sub-cards in the
        // group the purchase stays without a card, for the user to pick instead of a wrong guess.
        val candidates = subCardRepository.findActiveByLastFourDigitsAndGroupId(digits, paymentNotification.groupId)
        recordSubCardMatch(SubCardMatch.of(candidates.size))
        val subCard = candidates.singleOrNull() ?: return paymentNotification

        return paymentNotification.copy(
            paymentMethodId = subCard.paymentMethodId,
            subCardId = subCard.id,
        )
    }

    // Automatic purchases come with the group's API key, which does not say who bought: the card's
    // default is the only signal. Later changes to the default never touch existing purchases.
    private fun applyResponsible(paymentNotification: PaymentNotification, explicit: Responsible?): PaymentNotification {
        val cardId = paymentNotification.paymentMethodId
        val (source, userId) = when {
            explicit != null -> ResponsibleSource.EXPLICIT to explicit.toUserId()
            cardId == null -> ResponsibleSource.NO_CARD to null
            else -> ResponsibleSource.CARD_DEFAULT to
                paymentMethodRepository.findByIdAndGroupId(cardId, paymentNotification.groupId)?.defaultResponsibleUserId
        }
        meterRegistry.counter("controlai.expense_split.default_applied", "source", source.tag).increment()
        return paymentNotification.copy(responsibleUserId = userId)
    }

    private enum class ResponsibleSource(val tag: String) {
        EXPLICIT("explicit"),
        CARD_DEFAULT("card_default"),
        NO_CARD("no_card"),
    }

    private fun recordSubCardMatch(match: SubCardMatch) {
        meterRegistry.counter("payment_notification.subcard.match", "result", match.tag).increment()
    }

    private enum class SubCardMatch(val tag: String) {
        NONE("none"),
        MATCHED("matched"),
        AMBIGUOUS("ambiguous");

        companion object {
            fun of(candidateCount: Int): SubCardMatch = when (candidateCount) {
                0 -> NONE
                1 -> MATCHED
                else -> AMBIGUOUS
            }
        }
    }

    private fun createInstallments(notification: PaymentNotification) {
        val installments = createInstallmentsProvider.execute(
            parentId = notification.id,
            groupId = notification.groupId,
            totalInstallments = notification.numberOfInstallments,
            totalAmount = notification.amount,
            startDate = notification.purchasedAt.atZone(ZoneOffset.UTC).toLocalDate(),
            paymentMethodId = notification.paymentMethodId,
        )

        installments.map { YearMonth.from(it.dueDate) }.distinct().forEach { yearMonth ->
            ensureFutureBudgetGateway.execute(notification.groupId, yearMonth).getOrThrow()
        }
    }
}
