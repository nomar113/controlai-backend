package br.com.nomar.controlai.domain.expense_split.exception

// Well-formed request that breaks a rule of the group; the API answers 422 with the reason
class ExpenseSplitRejectedException(val reason: Reason, message: String) : RuntimeException(message) {
    enum class Reason { NOT_A_GROUP_MEMBER, INVALID_SPLIT_RULE }

    companion object {
        fun notAGroupMember() = ExpenseSplitRejectedException(Reason.NOT_A_GROUP_MEMBER, "A pessoa escolhida não faz parte do grupo")
        fun invalidRule(message: String) = ExpenseSplitRejectedException(Reason.INVALID_SPLIT_RULE, message)
    }
}
