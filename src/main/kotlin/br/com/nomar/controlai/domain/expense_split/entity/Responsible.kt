package br.com.nomar.controlai.domain.expense_split.entity

// Whose expense it is. The database stores it as a nullable user id, and this is the only place
// that translates null into "shared by the group".
sealed interface Responsible {
    data object Shared : Responsible
    data class Member(val userId: Long) : Responsible

    fun toUserId(): Long? = (this as? Member)?.userId

    companion object {
        fun fromUserId(userId: Long?): Responsible = userId?.let(::Member) ?: Shared
    }
}
